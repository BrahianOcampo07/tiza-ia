package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.options.RequestOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LineaBaseRendimientoE2ETest extends E2EBase {
    private static final int ESPERA_DE_LA_IA_MS = 300;

    private static double percentil(List<Double> muestras, double p) {
        List<Double> orden = new ArrayList<>(muestras);
        Collections.sort(orden);
        return orden.get(Math.max(0, (int) Math.ceil(p * orden.size()) - 1));
    }

    private static String fila(String nombre, List<Double> ms) {
        return String.format("| %s | %d | %.1f | %.1f | %.1f |%n", nombre, ms.size(), percentil(ms, 0.5), percentil(ms, 0.95),
                Collections.max(ms));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.tizaia.suscripciones.RepositorioPlanes repositorioPlanes;
    @org.springframework.beans.factory.annotation.Autowired
    private com.tizaia.suscripciones.RepositorioSuscripciones repositorioSuscripciones;

    private void darPlanAmplio(String sub) {
        var usuario = repositorioUsuarios.findBySub(sub).orElseThrow();
        var plan = repositorioPlanes.save(new com.tizaia.suscripciones.Plan("Línea base " + System.nanoTime(), "Cupo amplio para medir",
                java.math.BigDecimal.ZERO, "COP", com.tizaia.suscripciones.Periodicidad.MENSUAL, 100_000, List.of()));
        repositorioSuscripciones.findByUsuarioIdAndEstado(usuario.id(), com.tizaia.suscripciones.EstadoSuscripcion.ACTIVA).ifPresent(s -> {
            s.cancelar();
            repositorioSuscripciones.saveAndFlush(s);
        });
        repositorioSuscripciones.save(com.tizaia.suscripciones.Suscripcion.activa(usuario.id(), plan, java.time.Instant.now()));
    }

    private List<Double> medir(int calentamiento, int muestras, Supplier<APIResponse> peticion) {
        for (int i = 0; i < calentamiento; i++) {
            assertThat(peticion.get().ok()).isTrue();
        }
        List<Double> tiempos = new ArrayList<>();
        for (int i = 0; i < muestras; i++) {
            long inicio = System.nanoTime();
            APIResponse respuesta = peticion.get();
            tiempos.add((System.nanoTime() - inicio) / 1_000_000.0);
            assertThat(respuesta.ok()).as("la petición respondió con éxito").isTrue();
        }
        return tiempos;
    }

    @Test
    @DisplayName("CP-34: línea base de tiempos propios, tiempos de página y peso de recursos, separando la latencia de la IA")
    void lineaBase() throws IOException {
        doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        pagina.locator("meta[name='csrf-token']").waitFor(new com.microsoft.playwright.Locator.WaitForOptions()
                .setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED));
        String token = pagina.locator("meta[name='csrf-token']").getAttribute("content");
        String cabeceraCsrf = pagina.locator("meta[name='csrf-header']").getAttribute("content");
        RequestOptions envio = RequestOptions.create().setHeader(cabeceraCsrf, token)
                .setHeader("Content-Type", "application/json").setData("{\"texto\":\"Consulta de la línea base\"}");

        darPlanAmplio(sub);

        String idConversacion = null;
        for (int i = 0; i < 20; i++) {
            APIResponse creada = contexto.request().post(base() + "/api/conversaciones", envio);
            assertThat(creada.status()).isEqualTo(201);
            if (idConversacion == null) {
                idConversacion = creada.text().replaceAll(".*\"idConversacion\":\"([^\"]+)\".*", "$1");
            }
        }
        for (int i = 0; i < 2; i++) {
            assertThat(contexto.request().post(base() + "/api/conversaciones/" + idConversacion + "/mensajes", envio).status())
                    .isEqualTo(201);
        }
        String detalle = base() + "/api/conversaciones/" + idConversacion;

        StringBuilder informe = new StringBuilder("# Línea base de rendimiento (CP-34)\n\n");
        informe.append(String.format("Entorno: %s %s, Java %s, %d núcleos, navegador %s (sin cabeza), base H2 en memoria, "
                        + "aplicación y navegador en el mismo equipo. Las cifras son de ESTE equipo: sirven de referencia, no de umbral.%n%n",
                System.getProperty("os.name"), System.getProperty("os.version"), System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors(), pagina.context().browser().browserType().name() + " "
                        + pagina.context().browser().version()));

        informe.append("## Latencia propia de la API (milisegundos; 100 muestras tras 20 de calentamiento)\n\n"
                + "| Petición | n | p50 | p95 | máx |\n|---|---|---|---|---|\n");
        informe.append(fila("GET /api/conversaciones (20 conversaciones)", medir(20, 100, () -> contexto.request().get(base() + "/api/conversaciones"))));
        informe.append(fila("GET /api/conversaciones/{id} (6 mensajes)", medir(20, 100, () -> contexto.request().get(detalle))));
        informe.append(fila("GET /api/yo", medir(20, 100, () -> contexto.request().get(base() + "/api/yo"))));
        informe.append(fila("POST mensaje (IA simulada instantánea)",
                medir(20, 100, () -> contexto.request().post(detalle + "/mensajes", envio))));

        doAnswer(invocacion -> {
            Thread.sleep(ESPERA_DE_LA_IA_MS);
            return "Respuesta lenta de prueba";
        }).when(clienteIa).consultar(anyList());
        List<Double> conIaLenta = medir(3, 30, () -> contexto.request().post(detalle + "/mensajes", envio));
        List<Double> propiaConIa = new ArrayList<>();
        conIaLenta.forEach(t -> propiaConIa.add(t - ESPERA_DE_LA_IA_MS));
        informe.append(fila("POST mensaje con la IA tardando 300 ms (total)", conIaLenta));
        informe.append(fila("└ parte propia = total − 300 ms (aprox.)", propiaConIa));
        informe.append("\n");

        informe.append("## Páginas (milisegundos; 1.ª carga sin caché / mediana de 10 cargas con caché)\n\n"
                + "| Página | TTFB 1.ª | DOMContentLoaded 1.ª | carga 1.ª | carga mediana | LCP 1.ª | recursos | peso (KB, 1.ª) |\n|---|---|---|---|---|---|---|---|\n");
        for (String ruta : List.of("/", "/app", "/app/c/" + idConversacion)) {
            com.microsoft.playwright.BrowserContext frio = nuevoContexto();
            com.microsoft.playwright.Page p = nuevaPagina(frio);
            p.navigate(direccionDeSesion(sub, ruta));
            p.waitForLoadState();
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> m = (java.util.Map<String, Object>) p.evaluate("""
                    async () => {
                      const nav = performance.getEntriesByType('navigation')[0];
                      const recursos = performance.getEntriesByType('resource');
                      const lcp = await new Promise(r => { let v = 0;
                        try { new PerformanceObserver(l => { const e = l.getEntries(); v = e[e.length - 1].startTime; })
                              .observe({type: 'largest-contentful-paint', buffered: true}); } catch (e) {}
                        setTimeout(() => r(v), 300); });
                      return { ttfb: nav.responseStart, dcl: nav.domContentLoadedEventEnd, carga: nav.loadEventEnd, lcp: lcp,
                               n: recursos.length + 1,
                               bytes: recursos.reduce((s, x) -> s + (x.encodedBodySize || 0), nav.encodedBodySize || 0) };
                    }""".replace("(s, x) ->", "(s, x) =>"));
            List<Double> siguientes = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                p.navigate(base() + ruta);
                p.waitForLoadState();
                siguientes.add(((Number) p.evaluate("() => performance.getEntriesByType('navigation')[0].loadEventEnd")).doubleValue());
            }
            informe.append(String.format("| %s | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.1f |%n",
                    ruta.replaceAll("/c/[0-9a-f-]{36}", "/c/{id}"),
                    ((Number) m.get("ttfb")).doubleValue(), ((Number) m.get("dcl")).doubleValue(),
                    ((Number) m.get("carga")).doubleValue(), percentil(siguientes, 0.5), ((Number) m.get("lcp")).doubleValue(),
                    ((Number) m.get("n")).doubleValue(), ((Number) m.get("bytes")).doubleValue() / 1024.0));
        }

        Path salida = Path.of("target", "linea-base", "rendimiento.md");
        Files.createDirectories(salida.getParent());
        Files.writeString(salida, informe.toString());
        System.out.println(informe);
        assertThat(Files.size(salida)).isGreaterThan(500);
    }
}
