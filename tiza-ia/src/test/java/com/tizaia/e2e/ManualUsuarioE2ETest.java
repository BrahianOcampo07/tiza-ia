package com.tizaia.e2e;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Comprueba el manual de usuario interactivo (un archivo HTML fuera de la aplicación).
 * Se ejecuta solo con -Dtiza.manual=&lt;ruta del HTML&gt;; -Dtiza.manual.vistas=&lt;carpeta&gt; guarda capturas de revisión.
 */
@EnabledIfSystemProperty(named = "tiza.manual", matches = ".+")
class ManualUsuarioE2ETest extends E2EBase {

    private final List<String> hallazgos = new ArrayList<>();

    private void revisar(Page p, String donde) {
        var violaciones = new AxeBuilder(p).withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"))
                .analyze().getViolations();
        for (var v : violaciones) {
            hallazgos.add(donde + " axe " + v.getId() + ": " + v.getNodes().getFirst().getHtml());
        }
        int desborde = ((Number) p.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth")).intValue();
        if (desborde > 1) {
            hallazgos.add(donde + " desborda " + desborde + " px");
        }
    }

    private void vista(Page p, String nombre) {
        String carpeta = System.getProperty("tiza.manual.vistas");
        if (carpeta != null) {
            p.screenshot(new Page.ScreenshotOptions().setPath(Path.of(carpeta, nombre + ".png")));
        }
    }

    @Test
    @DisplayName("El manual navega, marca puntos, busca, amplía y cumple accesibilidad en escritorio y móvil")
    void manual() {
        String url = Path.of(System.getProperty("tiza.manual")).toUri().toString();
        for (int ancho : new int[] {1280, 375, 320}) {
            var ventana = nuevoContexto(new Browser.NewContextOptions().setViewportSize(ancho, 800));
            Page p = ventana.newPage();
            List<String> errores = new ArrayList<>();
            p.onPageError(errores::add);
            p.onRequest(r -> {
                if (r.url().startsWith("http")) {
                    errores.add("pide un recurso externo: " + r.url());
                }
            });
            p.navigate(url);
            revisar(p, "inicio " + ancho);
            vista(p, "inicio-" + ancho);

            Object temas = p.evaluate("[...document.querySelectorAll('article.tema')].map(a => a.id)");
            for (Object id : (List<?>) temas) {
                p.evaluate("id => location.hash = id", id);
                p.locator("article#" + id + ".activo").waitFor();
                p.evaluate("Promise.all([...document.querySelectorAll('article.activo img')].map(i => { i.loading = 'eager'; return i.decode(); }))");
                revisar(p, id + " " + ancho);
            }
            assertTrue(p.locator("#avance-texto").textContent().startsWith(((List<?>) temas).size() + " de "));

            p.evaluate("location.hash = 'nueva-consulta'");
            Locator pantalla = p.locator("article.activo .pantalla").first();
            pantalla.locator(".pin").nth(1).click();
            assertEquals("true", pantalla.locator(".punto").nth(1).getAttribute("aria-pressed"));
            assertEquals(1, pantalla.locator(".zona.ver").count());
            pantalla.locator(".guiar").click();
            assertEquals("true", pantalla.locator(".pin").nth(2).getAttribute("aria-pressed"));
            pantalla.scrollIntoViewIfNeeded();
            vista(p, "puntos-" + ancho);

            pantalla.locator(".ampliar").click();
            assertTrue(p.locator("#ampliada").isVisible());
            p.keyboard().press("Escape");
            assertTrue(p.locator("#ampliada").isHidden());

            p.locator("body").click(new Locator.ClickOptions().setPosition(ancho - 5, 300));
            p.keyboard().press("ArrowRight");
            p.locator("article#conversacion.activo").waitFor();

            if (ancho < 860) {
                assertTrue(p.locator("#lateral").isHidden());
                p.locator("#abrir-menu").click();
                p.locator("#lateral").waitFor();
                vista(p, "menu-" + ancho);
            }
            p.locator("#buscar").fill("AUDITORIA");
            p.locator("#lista-resultados a[href='#auditoria']").waitFor();
            p.locator("#buscar").press("Enter");
            p.keyboard().press("Enter");
            p.locator("article#auditoria.activo").waitFor();

            p.locator("#cambiar-tema").click();
            assertEquals("oscuro", p.locator("html").getAttribute("data-tema"));
            revisar(p, "auditoria oscuro " + ancho);
            vista(p, "oscuro-" + ancho);
            p.evaluate("location.hash = 'inicio'");
            p.locator("#inicio.activo").waitFor();
            revisar(p, "inicio oscuro " + ancho);
            p.evaluate("location.hash = 'nueva-consulta'");
            p.locator("article#nueva-consulta.activo").waitFor();
            p.locator("article.activo .punto").first().click();
            revisar(p, "puntos oscuro " + ancho);

            assertEquals(List.of(), errores);
        }
        assertEquals("", String.join("\n", hallazgos));
    }
}
