package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import com.tizaia.ia.ErrorIa;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ResilienciaE2ETest extends E2EBase {
    private static final Pattern URL_DE_CONVERSACION = Pattern.compile(".*/app/c/[0-9a-f-]{36}");

    private String sesionConConversacion(String sub) {
        iniciarSesion(pagina, sub);
        pagina.locator("#texto").fill("Consulta inicial");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        return pagina.url();
    }

    @Test
    @DisplayName("CP-33: un doble envío seguido solo envía una consulta y muestra un único mensaje")
    void dobleEnvioSoloEnviaUnaVez() {
        sesionConConversacion(subNuevo());
        doAnswer(invocacion -> {
            Thread.sleep(800);
            return "Respuesta lenta";
        }).when(clienteIa).consultar(anyList());
        List<String> envios = new CopyOnWriteArrayList<>();
        pagina.onRequest(r -> {
            if ("POST".equals(r.method()) && r.url().endsWith("/mensajes/flujo")) {
                envios.add(r.url());
            }
        });

        pagina.locator("#texto").fill("Pregunta con doble envío");
        pagina.evaluate("() => { const f = document.getElementById('formulario-consulta'); f.requestSubmit(); f.requestSubmit(); }");

        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Detener generación");
        assertThat(pagina.locator("#estado-envio")).containsText("Generando");
        assertThat(pagina.locator("#lista-mensajes article")).hasCount(2);
        assertThat(pagina.locator("#lista-mensajes").getByText("Pregunta con doble envío")).hasCount(1);
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Enviar consulta");
        assertThat(pagina.locator("#boton-enviar")).isEnabled();
        org.assertj.core.api.Assertions.assertThat(envios).hasSize(1);
    }

    @Test
    @DisplayName("CP-04: si la IA falla se muestra un aviso, la consulta se conserva y «Reintentar» funciona")
    void errorDeIaPermiteReintentar() {
        sesionConConversacion(subNuevo());
        doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada"))
                .doReturn("Respuesta tras reintentar").when(clienteIa).consultar(anyList());

        pagina.locator("#texto").fill("Consulta que fallará");
        pagina.locator("#boton-enviar").click();

        assertThat(pagina.locator("[role=alert]")).containsText("No pudimos obtener la respuesta");
        assertThat(pagina.locator("[role=alert]")).containsText("Tu consulta se conservó");
        assertThat(pagina.locator("#lista-mensajes").getByText("Consulta que fallará")).isVisible();
        assertThat(pagina.locator("#boton-enviar")).isEnabled();

        pagina.getByText("Reintentar").click();
        assertThat(pagina.locator("[role=alert]")).hasCount(0);
        assertThat(pagina.locator("#lista-mensajes article").last()).containsText("Respuesta tras reintentar");
    }

    @Test
    @DisplayName("CP-04: si la IA falla en la primera consulta, el reintento no crea una segunda conversación")
    void errorAlCrearConversacionNoDuplica() {
        iniciarSesion(pagina, subNuevo());
        doThrow(new ErrorIa(ErrorIa.Tipo.TIEMPO_AGOTADO, "tiempo agotado simulado"))
                .doReturn("Respuesta tras reintentar").when(clienteIa).consultar(anyList());

        pagina.locator("#texto").fill("Primera consulta que fallará");
        pagina.locator("#boton-enviar").click();
        assertThat(pagina.locator("[role=alert]")).containsText("tardó demasiado");
        pagina.waitForURL(URL_DE_CONVERSACION);

        pagina.getByText("Reintentar").click();
        assertThat(pagina.locator("#lista-mensajes article")).containsText("Respuesta tras reintentar");

        pagina.navigate(base() + "/app");
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(1);
    }

    @Test
    @DisplayName("CP-13: si la sesión vence, se pide iniciar sesión de nuevo y el texto escrito no se pierde")
    void sesionVencidaConservaElBorrador() {
        String sub = subNuevo();
        String urlDeLaConversacion = sesionConConversacion(sub);
        contexto.request().get(base() + "/__e2e/caducar");

        pagina.locator("#texto").fill("Borrador importante que no debe perderse");
        esperarRedireccionALogin(pagina, () -> pagina.locator("#boton-enviar").click());

        String ruta = URI.create(urlDeLaConversacion).getPath();
        pagina.navigate(direccionDeSesion(sub, ruta));
        pagina.waitForURL(urlDeLaConversacion);
        assertThat(pagina.locator("#texto")).hasValue("Borrador importante que no debe perderse");
    }

    @Test
    @DisplayName("CP-17/CP-18: una respuesta hostil de la IA y HTML escrito por el usuario se ven como texto y no se ejecutan")
    void salidaHostilNoSeEjecuta() {
        String hostil = "<script>window.__xss=1</script><img src=x onerror=\"window.__xss=1\"> [[${7*7}]]";
        doReturn(hostil).when(clienteIa).consultar(anyList());
        iniciarSesion(pagina, subNuevo());

        pagina.locator("#texto").fill("<b>negrita</b> <script>window.__xss=2</script>");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);

        assertThat(pagina.locator("#lista-mensajes article")).containsText("<script>window.__xss=1</script>");
        assertThat(pagina.locator("#lista-mensajes article")).containsText("[[${7*7}]]");
        assertThat(pagina.locator("#lista-mensajes")).containsText("<b>negrita</b>");
        org.assertj.core.api.Assertions.assertThat(pagina.evaluate("() => window.__xss")).isNull();
        assertThat(pagina.locator("#lista-mensajes [data-texto] img")).hasCount(0);
        assertThat(pagina.locator("#lista-mensajes b")).hasCount(0);

        pagina.locator("#texto").fill("Otra consulta");
        pagina.locator("#texto").press("Enter");
        assertThat(pagina.locator("#lista-mensajes article")).hasCount(2);
        org.assertj.core.api.Assertions.assertThat(pagina.evaluate("() => window.__xss")).isNull();
        assertThat(pagina.locator("#lista-mensajes [data-texto] img")).hasCount(0);
    }
}
