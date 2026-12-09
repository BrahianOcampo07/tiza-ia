package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"tiza.auth0.login-de-pruebas=true", "tiza.admin.correos=admin-login@ejemplo.invalid"})
class LoginE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String pantalla) {
        assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", pantalla).isEmpty();
    }

    @Test
    @DisplayName("Desde la portada se llega al acceso, se inicia sesión con correo y contraseña y se cierra la sesión")
    void flujoCompleto() {
        pagina.navigate(base() + "/");
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Iniciar sesión").setExact(true)).first().click();
        pagina.waitForURL(Pattern.compile(".*/login$"));
        assertThat(pagina.locator("#titular-marca").innerText()).contains("más segura");

        pagina.locator("#correo").fill("rectora.login@ejemplo.invalid");
        pagina.locator("#contrasena").fill("cualquier-cosa");
        pagina.locator("form button[type=submit]").click();
        pagina.waitForURL(Pattern.compile(".*/app$"));
        assertThat(pagina.locator("body").innerText()).contains("Nueva consulta").contains("rectora.login");
        pagina.locator("#boton-cuenta").click();
        assertThat(pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Administración")).count()).isZero();

        pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Cerrar sesión")).click();
        pagina.navigate(base() + "/app");
        pagina.waitForURL(Pattern.compile(".*/login$"));
    }

    @Test
    @DisplayName("Un correo de la lista de administradores entra con rol ADMIN; el rol no lo decide el formulario")
    void administradora() {
        pagina.navigate(base() + "/login");
        pagina.locator("#correo").fill("admin-login@ejemplo.invalid");
        pagina.locator("#contrasena").fill("x");
        pagina.locator("form button[type=submit]").click();
        pagina.waitForURL(Pattern.compile(".*/admin$"));
        assertThat(pagina.locator("h1").innerText()).isEqualTo("Panel general");
        pagina.locator("#boton-cuenta").click();
        assertThat(pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Cerrar sesión")).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("El registro pide nombre, usa el nombre escrito y los datos inválidos muestran un error accesible")
    void registroYErrores() {
        pagina.navigate(base() + "/login?registro=true");
        assertThat(pagina.locator("#nombre").count()).isEqualTo(1);
        pagina.locator("#correo").fill("correo-invalido");
        pagina.locator("#contrasena").fill("x");
        pagina.locator("form button[type=submit]").click();
        assertThat(pagina.url()).contains("/login?registro=true");
        assertThat((Boolean) pagina.locator("#correo").evaluate("e => e.validity.valid")).isFalse();
        assertThat((Boolean) pagina.locator("#contrasena").evaluate("e => e.validity.valid")).isFalse();

        pagina.locator("form").evaluate("f => { f.noValidate = true; }");
        pagina.locator("form button[type=submit]").click();
        pagina.locator("[role=alert]").waitFor();
        sinViolaciones(pagina, "acceso con error");

        pagina.locator("#nombre").fill("Elena Registro");
        pagina.locator("#correo").fill("elena.registro@ejemplo.invalid");
        pagina.locator("#contrasena").fill("clave-de-prueba-1");
        pagina.locator("form button[type=submit]").click();
        pagina.waitForURL(Pattern.compile(".*/app$"));
        assertThat(pagina.locator("body").innerText()).contains("Elena Registro");
    }

    @Test
    @DisplayName("El ojo muestra y oculta la contraseña y anuncia su estado")
    void verContrasena() {
        pagina.navigate(base() + "/login");
        var boton = pagina.locator("#ver-contrasena");
        assertThat(pagina.locator("#contrasena").getAttribute("type")).isEqualTo("password");
        boton.click();
        assertThat(pagina.locator("#contrasena").getAttribute("type")).isEqualTo("text");
        assertThat(boton.getAttribute("aria-pressed")).isEqualTo("true");
        boton.click();
        assertThat(pagina.locator("#contrasena").getAttribute("type")).isEqualTo("password");
    }

    @Test
    @DisplayName("CP-21: la pantalla de acceso (ingreso y registro) es accesible y no desborda en móvil")
    void accesibleYResponsiva() {
        pagina.navigate(base() + "/login");
        sinViolaciones(pagina, "acceso (escritorio)");
        pagina.screenshot(new Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target", "capturas", "10-login-escritorio.png")));
        pagina.navigate(base() + "/login?registro=true");
        sinViolaciones(pagina, "registro (escritorio)");
        for (int ancho : new int[] {320, 375, 768}) {
            pagina.setViewportSize(ancho, 800);
            pagina.navigate(base() + "/login");
            assertThat((Boolean) pagina.evaluate("document.documentElement.scrollWidth <= window.innerWidth"))
                    .as("sin desborde a %d px", ancho).isTrue();
        }
        sinViolaciones(pagina, "acceso (móvil)");
        pagina.setViewportSize(375, 800);
        pagina.screenshot(new Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target", "capturas", "11-login-movil.png")).setFullPage(true));
    }

    @Test
    @DisplayName("La pantalla de acceso cabe en la ventana sin desplazamiento, en escritorio y móvil, en ambas pestañas")
    void sinDesplazamiento() {
        int[][] tamanos = {{1920, 1080}, {1366, 768}, {1280, 650}, {768, 1024}, {390, 844}, {360, 700}};
        for (String ruta : new String[] {"/login", "/login?registro=true", "/login?error&registro=true"}) {
            for (int[] t : tamanos) {
                pagina.setViewportSize(t[0], t[1]);
                pagina.navigate(base() + ruta);
                Object[] medidas = ((java.util.List<?>) pagina.evaluate(
                        "() => [document.scrollingElement.scrollHeight, document.scrollingElement.clientHeight,"
                        + " document.scrollingElement.scrollWidth, document.scrollingElement.clientWidth]")).toArray();
                assertThat(((Number) medidas[0]).intValue()).as("alto en %s a %dx%d", ruta, t[0], t[1])
                        .isLessThanOrEqualTo(((Number) medidas[1]).intValue());
                assertThat(((Number) medidas[2]).intValue()).as("ancho en %s a %dx%d", ruta, t[0], t[1])
                        .isLessThanOrEqualTo(((Number) medidas[3]).intValue());
            }
        }
    }
}
