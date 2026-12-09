package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Download;
import com.microsoft.playwright.Page;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "tiza.registro.exigir-institucion=true")
class DocumentosE2ETest extends E2EBase {
    @Autowired
    private ServicioSuscripciones suscripciones;
    @Autowired
    private JdbcTemplate jdbc;

    private void sinViolaciones(Page p, String pantalla) {
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(p)
                        .withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa")).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", pantalla).isEmpty();
    }

    private void completarRegistro(String sub) {
        pagina.navigate(direccionDeSesion(sub, "/app"));
        pagina.waitForURL(base() + "/app/registro");
        pagina.locator("#registro-nombre").fill("Rectora de Prueba");
        pagina.locator("#registro-institucion").fill("Institución Educativa Central");
        pagina.locator("#formulario-registro button[type=submit]").click();
        pagina.waitForURL(base() + "/app");
    }

    @Test
    @DisplayName("El registro valida la institución y, con el plan Avanzado, se genera y descarga una resolución")
    void registroYDocumento() throws IOException {
        String sub = subNuevo();
        pagina.navigate(direccionDeSesion(sub, "/app"));
        pagina.waitForURL(base() + "/app/registro");
        pagina.locator("#formulario-registro button[type=submit]").click();
        assertThat(pagina.locator("#error-institucion")).containsText("Escribe el nombre");
        sinViolaciones(pagina, "registro");
        completarRegistro(sub);

        Long avanzado = jdbc.queryForObject("select id from plan where nombre = 'Avanzado'", Long.class);
        suscripciones.asignar(repositorioUsuarios.findBySub(sub).orElseThrow().id(), avanzado);
        pagina.reload();
        pagina.locator("#texto").fill("Un estudiante incumplió el manual de convivencia");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("data-generando", "false");

        pagina.locator("[data-abrir-documento]").click();
        assertThat(pagina.locator("#dialogo-documento")).isVisible();
        sinViolaciones(pagina, "diálogo de documento");
        pagina.locator("#formulario-documento button[type=submit]").click();
        assertThat(pagina.locator("article[data-documento='RESOLUCION'] [data-descargar]")).isVisible();
        sinViolaciones(pagina, "borrador generado");

        Download descarga = pagina.waitForDownload(() -> pagina.locator("article[data-documento] [data-descargar]").click());
        org.assertj.core.api.Assertions.assertThat(descarga.suggestedFilename()).isEqualTo("borrador-resolucion.doc");
        org.assertj.core.api.Assertions.assertThat(Files.readString(descarga.path())).contains("<p", "Respuesta de prueba").doesNotContain("data-crudo");

        pagina.reload();
        assertThat(pagina.locator("article[data-documento='RESOLUCION'] [data-descargar]")).isVisible();
    }

    @Test
    @DisplayName("El panel de contexto se actualiza al responder, es accesible, cabe en 320 px y se cierra con Escape")
    void panelDeContexto() {
        completarRegistro(subNuevo());
        assertThat(pagina.locator("#contexto")).isHidden();
        pagina.locator("#texto").fill("Consulta sobre convivencia");
        pagina.locator("#boton-enviar").click();
        assertThat(pagina.locator("#contexto summary")).containsText("%");
        pagina.reload();
        for (int ancho : new int[] {1280, 320}) {
            pagina.setViewportSize(ancho, 720);
            pagina.locator("#contexto summary").click();
            assertThat(pagina.locator("#contexto dl")).containsText("Mensajes que recuerda completos");
            sinViolaciones(pagina, "panel de contexto a " + ancho + " px");
            var caja = pagina.locator("#contexto > div").boundingBox();
            org.assertj.core.api.Assertions.assertThat(caja.x).isGreaterThanOrEqualTo(0);
            org.assertj.core.api.Assertions.assertThat(caja.x + caja.width).isLessThanOrEqualTo(ancho);
            org.assertj.core.api.Assertions.assertThat(caja.y).isGreaterThanOrEqualTo(0);
            pagina.keyboard().press("Escape");
            assertThat(pagina.locator("#contexto > div")).isHidden();
        }
    }

    @Test
    @DisplayName("Con el plan gratuito no aparece la acción: se indica que requiere el plan Avanzado")
    void sinPlanAvanzado() {
        completarRegistro(subNuevo());
        pagina.locator("#texto").fill("Consulta con plan gratuito");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
        assertThat(pagina.locator("[data-abrir-documento]")).hasCount(0);
        assertThat(pagina.getByText("Generar documentos requiere el plan Avanzado")).isVisible();
    }
}
