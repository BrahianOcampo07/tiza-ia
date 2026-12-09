package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.AxeResults;
import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.Page;
import com.tizaia.ia.ErrorIa;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccesibilidadE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void verificar(Page p, String pantalla) {
        p.waitForTimeout(500); // deja terminar las transiciones de entrada antes de medir contraste
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        AxeResults resultados = new AxeBuilder(p).withTags(ETIQUETAS).analyze();
        List<Rule> violaciones = resultados.getViolations();
        String detalle = violaciones.stream()
                .map(v -> "- " + v.getId() + " (" + v.getImpact() + "): " + v.getHelp() + "\n    "
                        + v.getNodes().stream().limit(3).map(n -> n.getHtml()).collect(Collectors.joining("\n    ")))
                .collect(Collectors.joining("\n"));
        assertThat(violaciones).as("violaciones de accesibilidad en «%s»:%n%s", pantalla, detalle).isEmpty();
    }

    @Test
    @DisplayName("CP-21: la portada pública no tiene violaciones WCAG 2.2 AA")
    void portada() {
        pagina.navigate(base() + "/");
        verificar(pagina, "portada");
    }

    @Test
    @DisplayName("CP-21: la pantalla de consulta (vacía y con conversación) no tiene violaciones WCAG 2.2 AA")
    void consulta() {
        iniciarSesion(pagina, subNuevo());
        verificar(pagina, "consulta vacía");
        pagina.locator("#texto").fill("¿Qué pasos debo seguir antes de una sanción?");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        verificar(pagina, "conversación con mensajes");
    }

    @Test
    @DisplayName("CP-21: el estado de error (aviso con «Reintentar») es accesible")
    void estadoDeError() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Primera");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada")).when(clienteIa).consultar(anyList());
        pagina.locator("#texto").fill("Consulta que fallará");
        pagina.locator("#boton-enviar").click();
        pagina.locator("[role=alert]").waitFor();
        verificar(pagina, "estado de error");
    }

    @Test
    @DisplayName("CP-21: el perfil (con y sin el aviso de registro incompleto) y la página 404 son accesibles")
    void perfilYError() {
        iniciarSesion(pagina, subNuevo());
        pagina.navigate(base() + "/app/perfil");
        pagina.locator("#formulario-perfil").waitFor();
        verificar(pagina, "perfil con aviso de registro incompleto");
        pagina.locator("#nombre").fill("Rectora de Prueba");
        pagina.locator("#institucion").fill("Colegio de Prueba");
        pagina.locator("#boton-guardar").click();
        pagina.locator("#estado-perfil").getByText("Cambios guardados.").waitFor();
        pagina.navigate(base() + "/app/perfil");
        pagina.locator("#formulario-perfil").waitFor();
        verificar(pagina, "perfil completo");
        pagina.navigate(base() + "/app/c/00000000-0000-4000-8000-0000000000ff");
        verificar(pagina, "página 404");
    }

    @Test
    @DisplayName("CP-21: en pantalla pequeña, con el menú del historial abierto, no hay violaciones")
    void menuEnMovil() {
        pagina.setViewportSize(375, 812);
        iniciarSesion(pagina, subNuevo());
        verificar(pagina, "consulta en móvil (menú cerrado)");
        pagina.locator("#boton-menu").click();
        verificar(pagina, "consulta en móvil (menú abierto)");
    }
}
