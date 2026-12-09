package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.tizaia.PruebaIntegracion;
import com.tizaia.ia.ClienteIA;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=" + PruebaIntegracion.BD_EN_MEMORIA,
                "tiza.conversaciones.consultas-por-minuto=1000",
                "tiza.auth0.url-retorno=/"})
@Import(ConfiguracionE2E.class)
abstract class E2EBase {
    @org.springframework.boot.test.web.server.LocalServerPort
    private int puerto;

    @MockitoBean(answers = org.mockito.Answers.CALLS_REAL_METHODS)
    protected ClienteIA clienteIa;

    @org.springframework.beans.factory.annotation.Autowired
    protected com.tizaia.cuentas.RepositorioUsuarios repositorioUsuarios;

    private static Playwright playwright;
    private static Browser navegador;

    protected BrowserContext contexto;
    protected Page pagina;
    protected final List<String> violacionesCsp = new ArrayList<>();
    protected final List<String> erroresDePagina = new ArrayList<>();
    private final List<BrowserContext> contextos = new ArrayList<>();

    @BeforeAll
    static void abrirNavegador() {
        playwright = Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        if ("msedge".equals(System.getProperty("e2e.navegador"))) {
            navegador = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setChannel("msedge"));
            return;
        }
        try {
            navegador = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
        } catch (PlaywrightException e) {
            navegador = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setChannel("msedge"));
        }
    }

    @AfterAll
    static void cerrarNavegador() {
        if (navegador != null) {
            navegador.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    @BeforeEach
    void abrirPagina() {
        doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());
        contexto = nuevoContexto();
        pagina = nuevaPagina(contexto);
    }

    protected BrowserContext nuevoContexto() {
        return nuevoContexto(new Browser.NewContextOptions().setViewportSize(1280, 800).setLocale("es-CO"));
    }

    protected BrowserContext nuevoContexto(Browser.NewContextOptions opciones) {
        BrowserContext nuevo = navegador.newContext(opciones);
        contextos.add(nuevo);
        return nuevo;
    }

    protected void esperarRedireccionALogin(Page destino, Runnable accion) {
        List<String> pedidas = new CopyOnWriteArrayList<>();
        java.util.function.Consumer<com.microsoft.playwright.Request> oyente = r -> pedidas.add(r.url());
        destino.onRequest(oyente);
        try {
            accion.run();
        } catch (PlaywrightException e) {
        }
        long limite = System.currentTimeMillis() + 5000;
        while (pedidas.stream().noneMatch(E2EBase::esAutorizacionDeAuth0) && System.currentTimeMillis() < limite) {
            destino.waitForTimeout(100);
        }
        destino.offRequest(oyente);
        try {
            destino.waitForURL(url -> url.startsWith("chrome-error://") || url.startsWith("about:blank"),
                    new Page.WaitForURLOptions().setTimeout(5000));
        } catch (PlaywrightException e) {
        }
        assertThat(pedidas).as("peticiones del navegador").anyMatch(E2EBase::esAutorizacionDeAuth0);
        String autorizacion = pedidas.stream().filter(E2EBase::esAutorizacionDeAuth0).findFirst().orElseThrow();
        assertThat(autorizacion).contains("response_type=code", "scope=openid", "state=", "nonce=", "code_challenge=");
    }

    private static boolean esAutorizacionDeAuth0(String url) {
        return url.startsWith("https://auth0-sin-configurar.invalid/authorize?");
    }

    @AfterEach
    void cerrarPaginaYVerificarCsp() {
        contextos.forEach(BrowserContext::close);
        contextos.clear();
        assertThat(violacionesCsp).as("violaciones de la política de contenido").isEmpty();
        assertThat(erroresDePagina).as("errores de JavaScript no controlados").isEmpty();
    }

    protected Page nuevaPagina(BrowserContext destino) {
        Page nueva = destino.newPage();
        nueva.onConsoleMessage(mensaje -> {
            String texto = mensaje.text();
            if (texto.contains("Content Security Policy") || texto.startsWith("Refused to")) {
                violacionesCsp.add(texto);
            }
        });
        nueva.onPageError(error -> erroresDePagina.add(error));
        return nueva;
    }

    protected String base() {
        return "http://127.0.0.1:" + puerto;
    }

    protected static String subNuevo() {
        return "auth0|e2e-" + UUID.randomUUID();
    }

    protected void iniciarSesion(Page destino, String sub) {
        destino.navigate(direccionDeSesion(sub, "/app"));
        destino.waitForURL(base() + "/app");
    }

    protected String direccionDeSesion(String sub, String destino) {
        return base() + "/__e2e/sesion?sub=" + URLEncoder.encode(sub, StandardCharsets.UTF_8)
                + "&destino=" + URLEncoder.encode(destino, StandardCharsets.UTF_8);
    }

    private static int puertoLibre() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("No hay un puerto libre para las pruebas E2E", e);
        }
    }
}
