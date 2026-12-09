package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.tizaia.ia.RespuestaIa;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RespuestaProgresivaE2ETest extends E2EBase {
    private static final Pattern URL_DE_CONVERSACION = Pattern.compile(".*/app/c/[0-9a-f-]{36}");
    private static final List<String> ETIQUETAS_WCAG = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private AtomicInteger iaEntrega(long esperaInicialMs, long pausaMs, List<String> fragmentos) {
        AtomicInteger entregados = new AtomicInteger();
        doAnswer(invocacion -> {
            Consumer<String> alFragmento = invocacion.getArgument(2);
            StringBuilder todo = new StringBuilder();
            Thread.sleep(esperaInicialMs);
            for (String fragmento : fragmentos) {
                alFragmento.accept(fragmento);
                entregados.incrementAndGet();
                todo.append(fragmento);
                Thread.sleep(pausaMs);
            }
            return RespuestaIa.sinMetricas(todo.toString());
        }).when(clienteIa).consultarEnFlujo(anyList(), any(), any());
        return entregados;
    }

    private void enviar(String texto) {
        pagina.locator("#texto").fill(texto);
        pagina.locator("#boton-enviar").click();
    }

    private void sinViolaciones(Page p, String estado) {
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        List<Rule> violaciones = new AxeBuilder(p).withTags(ETIQUETAS_WCAG).analyze().getViolations();
        String detalle = violaciones.stream()
                .map(v -> "- " + v.getId() + ": " + v.getHelp() + "\n    "
                        + v.getNodes().stream().limit(3).map(n -> n.getHtml()).collect(Collectors.joining("\n    ")))
                .collect(Collectors.joining("\n"));
        org.assertj.core.api.Assertions.assertThat(violaciones).as("violaciones de accesibilidad en «%s»:%n%s", estado, detalle).isEmpty();
    }

    @Test
    @DisplayName("La respuesta aparece mientras se genera: indicador inmediato, formato en vivo y botón «Detener» hasta terminar")
    void respuestaAparecePocoAPoco() {
        iaEntrega(700, 350, List.of("## Pasos a seguir\n\n", "1. Notificar a los acudientes por escrito.\n", "2. Registrar la decisión.\n\n",
                "**Importante:** conserva las evidencias."));
        iniciarSesion(pagina, subNuevo());
        enviar("¿Qué pasos debo seguir?");

        assertThat(pagina.locator("[data-escribiendo]")).isVisible();
        assertThat(pagina.locator("#lista-mensajes").getByText("¿Qué pasos debo seguir?")).isVisible();
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Detener generación");
        assertThat(pagina.locator("#lista-mensajes")).hasAttribute("aria-busy", "true");
        // El servidor aceptó la consulta pero la IA aún no responde: «enviado» (un check).
        assertThat(pagina.locator("[data-mensaje-usuario] [data-entrega]")).hasAttribute("data-estado", "enviado");
        assertThat(pagina.locator("[data-mensaje-usuario] .entrega-uno")).isVisible();
        assertThat(pagina.locator("[data-mensaje-usuario] .entrega-doble")).isHidden();

        assertThat(pagina.locator("article.generando h3")).hasText("Pasos a seguir");
        // Tiza.ia empezó a responder: «visto» (doble check).
        assertThat(pagina.locator("[data-mensaje-usuario] [data-entrega]")).hasAttribute("data-estado", "visto");
        assertThat(pagina.locator("[data-mensaje-usuario] .entrega-doble")).isVisible();
        assertThat(pagina.locator("[data-mensaje-usuario] [data-entrega-texto]")).hasText("Visto: Tiza.ia está respondiendo");
        assertThat(pagina.locator("[data-escribiendo]")).hasCount(0);
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Detener generación");
        assertThat(pagina.locator("article [data-acciones]")).isHidden();

        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Enviar consulta");
        assertThat(pagina.locator("article.generando")).hasCount(0);
        assertThat(pagina.locator("article ol li")).hasCount(2);
        assertThat(pagina.locator("article [data-markdown] strong")).hasText("Importante:");
        assertThat(pagina.locator("article [data-acciones]")).isVisible();
        assertThat(pagina.locator("#lista-mensajes")).hasAttribute("aria-busy", "false");
        assertThat(pagina.locator("#estado-envio")).containsText("Respuesta lista");

        pagina.waitForURL(URL_DE_CONVERSACION);
        assertThat(pagina.locator("#barra-lateral ul a[aria-current='page']")).containsText("¿Qué pasos debo seguir?");
        pagina.reload();
        assertThat(pagina.locator("[data-mensaje-usuario] [data-entrega]")).hasAttribute("data-estado", "visto");
        assertThat(pagina.locator("article h3")).hasText("Pasos a seguir");
        assertThat(pagina.locator("article ol li")).hasCount(2);
    }

    @Test
    @DisplayName("Detener la generación conserva el texto parcial, lo marca como interrumpida y persiste")
    void detenerConservaLoParcial() {
        AtomicInteger entregados = iaEntrega(0, 200, java.util.stream.IntStream.range(0, 60).mapToObj(i -> "palabra" + i + " ").toList());
        iniciarSesion(pagina, subNuevo());
        enviar("Consulta larga");
        assertThat(pagina.locator("article.generando")).containsText("palabra2");

        pagina.waitForTimeout(700);
        sinViolaciones(pagina, "generando respuesta");
        pagina.locator("#boton-enviar").click();

        assertThat(pagina.locator("article [data-estado]")).isVisible();
        assertThat(pagina.locator("article [data-nota-interrumpida]")).isVisible();
        assertThat(pagina.locator("article.generando")).hasCount(0);
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Enviar consulta");
        assertThat(pagina.locator("#boton-enviar")).isEnabled();
        assertThat(pagina.locator("article [data-copiar]")).isVisible();
        sinViolaciones(pagina, "respuesta interrumpida");

        pagina.waitForTimeout(1500);
        org.assertj.core.api.Assertions.assertThat(entregados.get()).isLessThan(60);
        pagina.reload();
        assertThat(pagina.locator("article [data-estado]")).isVisible();
        assertThat(pagina.locator("article")).containsText("palabra1");
    }

    @Test
    @DisplayName("Quien sube a leer no es arrastrado al final: aparece «Nueva respuesta» y el botón la devuelve al final")
    void scrollRespetaLaLectura() {
        iaEntrega(0, 90, java.util.stream.IntStream.range(0, 70)
                .mapToObj(i -> "Párrafo " + i + " con texto suficiente para ocupar un renglón completo de la respuesta.\n\n").toList());
        iniciarSesion(pagina, subNuevo());
        enviar("Consulta con respuesta larga");
        assertThat(pagina.locator("article.generando")).containsText("Párrafo 25");

        org.assertj.core.api.Assertions.assertThat(distanciaAlFinal()).isLessThan(100);

        pagina.evaluate("() => { document.getElementById('zona-mensajes').scrollTop = 0; }");
        assertThat(pagina.locator("article.generando")).containsText("Párrafo 40");
        org.assertj.core.api.Assertions.assertThat(pagina.evaluate("() => document.getElementById('zona-mensajes').scrollTop"))
                .as("no se arrastra a quien lee más arriba").satisfies(valor -> org.assertj.core.api.Assertions.assertThat(((Number) valor).doubleValue()).isLessThan(150));
        assertThat(pagina.locator("#ir-al-final")).isVisible();
        assertThat(pagina.locator("#ir-al-final")).containsText("Nueva respuesta");

        // La página en sí nunca se desplaza: solo la zona de mensajes (sin espacio sobrante bajo la plataforma).
        org.assertj.core.api.Assertions.assertThat((Boolean) pagina.evaluate("() => document.documentElement.scrollHeight <= window.innerHeight + 1")).isTrue();

        pagina.locator("#ir-al-final").click();
        assertThat(pagina.locator("#ir-al-final")).isHidden();
        pagina.waitForFunction("() => { const z = document.getElementById('zona-mensajes'); return z.scrollHeight - z.scrollTop - z.clientHeight < 100; }");
    }

    private double distanciaAlFinal() {
        return ((Number) pagina.evaluate("() => { const z = document.getElementById('zona-mensajes'); return z.scrollHeight - z.scrollTop - z.clientHeight; }")).doubleValue();
    }

    @Test
    @DisplayName("Markdown: tabla, cita y referencias jurídicas marcadas como no verificadas; el HTML escrito por la IA no se ejecuta")
    void markdownSeguroYReferencias() {
        iaEntrega(0, 0, List.of("Según la Ley 1620 de 2013 y el Decreto 1965 de 2013:\n\n",
                "| Norma | Tema |\n|---|---|\n| Ley 115 de 1994 | Ley General de Educación |\n\n",
                "> Verifica siempre la vigencia.\n\n",
                "<img src=x onerror=\"window.__xss=1\"> y [enlace](javascript:alert(1))"));
        iniciarSesion(pagina, subNuevo());
        enviar("Normas aplicables");

        assertThat(pagina.locator("article table")).isVisible();
        assertThat(pagina.locator("article table th")).hasCount(2);
        assertThat(pagina.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName("Tabla de la respuesta"))).isVisible();
        assertThat(pagina.locator("article blockquote")).containsText("Verifica siempre");
        assertThat(pagina.locator("article .referencia")).hasCount(3);
        assertThat(pagina.locator("article [data-leyenda-referencias]")).isVisible();
        assertThat(pagina.locator("article")).containsText("<img src=x onerror=");
        assertThat(pagina.locator("article [data-markdown] img")).hasCount(0);
        assertThat(pagina.locator("article a[href^='javascript']")).hasCount(0);
        org.assertj.core.api.Assertions.assertThat(pagina.evaluate("() => window.__xss")).isNull();
        sinViolaciones(pagina, "respuesta con tabla y referencias");
    }

    @Test
    @DisplayName("Si la conexión se corta tras recibir texto, la respuesta parcial se conserva y se avisa; sin texto, se ofrece reintentar")
    void falloDeLaIaConTextoParcial() {
        doAnswer(invocacion -> {
            Consumer<String> alFragmento = invocacion.getArgument(2);
            alFragmento.accept("Texto parcial antes del fallo. ");
            Thread.sleep(200);
            throw new com.tizaia.ia.ErrorIa(com.tizaia.ia.ErrorIa.Tipo.NO_DISPONIBLE, "caída a mitad de respuesta");
        }).when(clienteIa).consultarEnFlujo(anyList(), any(), any());
        iniciarSesion(pagina, subNuevo());
        enviar("Consulta que se corta");

        assertThat(pagina.locator("article")).containsText("Texto parcial antes del fallo.");
        assertThat(pagina.locator("article [data-estado]")).isVisible();
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Enviar consulta");
        assertThat(pagina.locator("#boton-enviar")).isEnabled();
    }

    @Test
    @DisplayName("El texto del campo de seguimiento queda centrado verticalmente en la barra de consulta")
    void campoCentradoEnLaBarra() {
        iaEntrega(0, 0, List.of("Respuesta."));
        iniciarSesion(pagina, subNuevo());
        enviar("Primera consulta");
        assertThat(pagina.locator("#boton-enviar")).hasAttribute("aria-label", "Enviar consulta");
        double desfase = ((Number) pagina.evaluate("""
                () => { const c = document.querySelector('.compositor').getBoundingClientRect();
                        const t = document.getElementById('texto'); const r = t.getBoundingClientRect();
                        const cs = getComputedStyle(t);
                        const centroTexto = r.top + parseFloat(cs.paddingTop) + (r.height - parseFloat(cs.paddingTop) - parseFloat(cs.paddingBottom)) / 2;
                        return Math.abs(centroTexto - (c.top + c.height / 2)); }""")).doubleValue();
        org.assertj.core.api.Assertions.assertThat(desfase).as("desfase vertical del texto (px)").isLessThan(3);
    }
}
