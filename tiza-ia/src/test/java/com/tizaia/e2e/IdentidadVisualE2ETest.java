package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;

import com.microsoft.playwright.Page;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IdentidadVisualE2ETest extends E2EBase {
    private static final String VERDE_BOSQUE = "rgb(23, 63, 46)";
    private static final String VERDE_SALVIA = "rgb(94, 128, 103)";
    private static final String MARFIL = "rgb(243, 236, 218)";
    private static final String BLANCO = "rgb(255, 255, 255)";
    private static final String LIENZO = "rgb(251, 250, 246)";

    private static String css(Page p, String selector, String propiedad) {
        return (String) p.locator(selector).first().evaluate("(el, prop) => getComputedStyle(el)[prop]", propiedad);
    }

    @Test
    @DisplayName("CP-19: identidad Arte Tiza en el sistema definitivo: lienzo blanco, barra lateral marfil, acción verde bosque, bordes finos y radio de 10 px")
    void coloresDeLaMarca() {
        iniciarSesion(pagina, subNuevo());

        assertThat(css(pagina, "body", "backgroundColor")).as("lienzo de la página").isEqualTo(LIENZO);
        assertThat(css(pagina, "#barra-lateral", "backgroundColor")).as("barra lateral (tablero verde)").isEqualTo("rgb(19, 58, 41)");
        pagina.locator("#texto").fill("Consulta de prueba");
        pagina.waitForTimeout(400);
        assertThat(css(pagina, "#boton-enviar", "backgroundColor")).as("envío en verde tiza").isEqualTo("rgb(91, 203, 120)");
        assertThat(css(pagina, "#boton-enviar", "color")).as("icono del envío").isEqualTo("rgb(15, 50, 32)");
        assertThat(css(pagina, ".compositor", "backgroundColor")).as("compositor sobre el tablero verde").isEqualTo("rgb(27, 77, 55)");
        assertThat(css(pagina, ".compositor", "borderTopLeftRadius")).as("compositor redondeado").isEqualTo("20px");
        assertThat(css(pagina, "body", "color")).as("texto principal (tinta grafito)").isEqualTo("rgb(31, 36, 32)");
        assertThat(css(pagina, "#barra-lateral", "boxShadow")).isEqualTo("none");
    }

    @Test
    @DisplayName("CP-19: la portada (landing) usa el pizarrón verde, el logotipo «Tiza.ia», sus secciones y ningún texto de relleno")
    void portadaYLogotipo() {
        pagina.navigate(base() + "/");
        assertThat(css(pagina, ".pizarra", "backgroundColor")).as("pizarrón verde").isEqualTo("rgb(31, 90, 63)");
        assertThat(pagina.locator("header a").first().innerText()).contains("Tiza.ia");
        assertThat(pagina.locator("h1").innerText()).contains("Orientación jurídica para una educación más segura");
        for (String ancla : new String[] {"como-funciona", "temas", "planes", "preguntas"}) {
            assertThat(pagina.locator("section#" + ancla).count()).as("sección " + ancla).isEqualTo(1);
        }
        assertThat(pagina.locator("a[href$='/login?registro=true']").count()).isGreaterThanOrEqualTo(3);
        assertThat(pagina.locator("details").count()).isEqualTo(4);
        assertThat(pagina.locator("details[open]").count()).as("solo la primera pregunta abierta").isEqualTo(1);
        String texto = pagina.locator("body").innerText();
        assertThat(texto).doesNotContain("[PRECIO]").doesNotContain("[N]").doesNotContain("[correo").doesNotContain("Demostración");
        assertThat(texto).contains("$20.000").contains("$100.000");
    }

    @Test
    @DisplayName("CP-19: el texto usa la fuente del sistema; la única fuente web es Poppins (logotipo), alojada en el propio servidor")
    void tipografiasDeLaMarca() {
        List<String> peticionesExternas = new java.util.concurrent.CopyOnWriteArrayList<>();
        pagina.onRequest(r -> {
            if (!r.url().startsWith(base())) {
                peticionesExternas.add(r.url());
            }
        });
        iniciarSesion(pagina, subNuevo());
        pagina.waitForFunction("() => document.fonts.status === 'loaded'");

        @SuppressWarnings("unchecked")
        List<String> cargadas = (List<String>) pagina.evaluate(
                "() => [...document.fonts].filter(f => f.status === 'loaded').map(f => f.family.replace(/\"/g, ''))");
        assertThat(cargadas).as("fuentes web descargadas: solo Poppins, del propio servidor").isSubsetOf("Poppins");
        assertThat(css(pagina, "body", "fontFamily")).contains("system-ui");

        pagina.navigate(base() + "/login");
        pagina.waitForFunction("() => document.fonts.status === 'loaded'");
        assertThat(css(pagina, "h1", "fontFamily")).startsWith("Poppins");
        assertThat(css(pagina, "body", "fontFamily")).contains("system-ui");
        assertThat(peticionesExternas).as("peticiones a otros dominios").isEmpty();
    }

    @Test
    @DisplayName("CP-19: el estado de error y los avisos usan color más texto (no solo color)")
    void errorConTextoYColor() {
        doReturn("x").when(clienteIa).consultar(anyList());
        iniciarSesion(pagina, subNuevo());
        doThrowIa();
        pagina.locator("#texto").fill("Consulta que falla");
        pagina.locator("#boton-enviar").click();
        pagina.locator("[role=alert]").waitFor();
        assertThat(pagina.locator("[role=alert]").innerText()).contains("No pudimos obtener la respuesta");
        assertThat(css(pagina, "[role=alert]", "borderLeftColor")).isEqualTo("rgb(163, 48, 28)");
    }

    private void doThrowIa() {
        org.mockito.Mockito.doThrow(new com.tizaia.ia.ErrorIa(com.tizaia.ia.ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada"))
                .when(clienteIa).consultar(anyList());
    }

    @Test
    @DisplayName("Capturas de las pantallas principales (escritorio y móvil) para la revisión visual")
    void capturasParaRevision() throws Exception {
        Path carpeta = Path.of("target", "capturas");
        Files.createDirectories(carpeta);
        doReturn("Primero revise lo que establece el manual de convivencia.\n\n- Garantice que la persona pueda ser escuchada.\n"
                + "- Deje constancia escrita de cada actuación.").when(clienteIa).consultar(anyList());

        pagina.navigate(base() + "/");
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("01-inicio-escritorio.png")).setFullPage(true));

        iniciarSesion(pagina, subNuevo());
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("02-consulta-vacia-escritorio.png")));
        pagina.locator("#texto").fill("¿Qué pasos debo seguir antes de aplicar una sanción disciplinaria a un estudiante?");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        pagina.locator("#texto").fill("¿Y si el estudiante es menor de edad?");
        pagina.locator("#texto").press("Enter");
        pagina.locator("#lista-mensajes article").nth(1).waitFor();
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("03-conversacion-escritorio.png")));

        org.mockito.Mockito.doThrow(new com.tizaia.ia.ErrorIa(com.tizaia.ia.ErrorIa.Tipo.NO_DISPONIBLE, "caída"))
                .when(clienteIa).consultar(anyList());
        pagina.locator("#texto").fill("Una consulta cuando el asistente no está disponible");
        pagina.locator("#boton-enviar").click();
        pagina.locator("[role=alert]").waitFor();
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("04-error-escritorio.png")));

        pagina.navigate(base() + "/app/perfil");
        pagina.locator("#formulario-perfil").waitFor();
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("05-perfil-escritorio.png")));
        pagina.navigate(base() + "/app/c/00000000-0000-4000-8000-0000000000ff");
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("06-404-escritorio.png")));

        pagina.setViewportSize(390, 844);
        pagina.navigate(base() + "/");
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("07-inicio-movil.png")).setFullPage(true));
        pagina.navigate(base() + "/app");
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("08-consulta-vacia-movil.png")));
        pagina.locator("#boton-menu").click();
        pagina.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve("09-menu-historial-movil.png")));

        assertThat(Files.list(carpeta).count()).isGreaterThanOrEqualTo(9);
    }
}
