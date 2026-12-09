package com.tizaia.e2e;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Auditoría automática de todas las vistas (usuario, administración y públicas) en escritorio y móvil:
 * axe-core WCAG 2.2 A/AA, desborde horizontal, un único h1, región principal y objetivos táctiles de al menos 24 px.
 */
class AuditoriaVistasE2ETest extends E2EBase {

    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private static final String REVISION_DOM = """
            () => {
              const problemas = [];
              const h1 = [...document.querySelectorAll('h1')].filter(e => e.offsetParent !== null || e.classList.contains('sr-only'));
              if (h1.length !== 1) problemas.push('h1 visibles/sr-only: ' + h1.length);
              if (!document.querySelector('main, [role=main]')) problemas.push('sin región principal');
              if (document.documentElement.scrollWidth > window.innerWidth + 1) problemas.push('desborde horizontal ' + document.documentElement.scrollWidth + '>' + window.innerWidth);
              const pequenos = [...document.querySelectorAll('a[href], button, input:not([type=hidden]), select, textarea, summary, [role=tab], [role=menuitem]')]
                .filter(e => { const r = e.getBoundingClientRect(); const cs = getComputedStyle(e);
                  return r.width > 0 && r.height > 0 && cs.visibility !== 'hidden' && !e.closest('[hidden]') && !e.classList.contains('salto') && !e.closest('.sr-only')
                    && !(e.tagName === 'A' && cs.display === 'inline')
                    && (r.width < 24 || r.height < 24); })
                .map(e => e.tagName.toLowerCase() + '[' + (e.getAttribute('aria-label') || e.textContent.trim().slice(0, 25)) + '] ' + Math.round(e.getBoundingClientRect().width) + 'x' + Math.round(e.getBoundingClientRect().height));
              if (pequenos.length) problemas.push('objetivos < 24 px: ' + pequenos.slice(0, 6).join('; '));
              return problemas;
            }""";

    private void revisar(Page p, String ruta, String ancho, List<String> hallazgos) {
        p.waitForLoadState();
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        var violaciones = new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations();
        for (var v : violaciones) {
            hallazgos.add(ruta + " (" + ancho + ") axe " + v.getId() + " [" + v.getImpact() + "]: "
                    + v.getNodes().stream().limit(3).map(n -> n.getHtml().replaceAll("\s+", " ")).map(h -> h.substring(0, Math.min(h.length(), 140)))
                    .collect(Collectors.joining(" || ")));
        }
        @SuppressWarnings("unchecked")
        List<String> dom = (List<String>) p.evaluate(REVISION_DOM);
        dom.forEach(d -> hallazgos.add(ruta + " (" + ancho + ") " + d));
    }

    @Test
    @DisplayName("Auditoría: todas las vistas cumplen axe, no desbordan y tienen estructura mínima en escritorio y móvil")
    void todasLasVistas() {
        String sub = subNuevo();
        String subAdmin = subNuevo();
        iniciarSesion(pagina, sub);
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora Auditoría",
                "adm-au-" + subAdmin.substring(subAdmin.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        String idUsuario = repositorioUsuarios.findBySub(sub).orElseThrow().id().toString();

        List<String> publicas = List.of("/login", "/planes", "/terminos", "/privacidad", "/");
        List<String> deUsuario = List.of("/app", "/ruta-que-no-existe");
        List<String> deAdmin = List.of("/admin", "/admin/usuarios", "/admin/usuarios/" + idUsuario, "/admin/suscripciones",
                "/admin/suscripciones?pestana=planes", "/admin/tokens", "/admin/auditoria");
        List<String> hallazgos = new ArrayList<>();

        int[][] tamanos = {{1280, 800}, {375, 740}, {320, 568}};
        for (int[] t : tamanos) {
            String ancho = t[0] + "px";
            for (String modo : List.of("publica", "usuario", "admin")) {
                var contexto = nuevoContexto(new Browser.NewContextOptions().setViewportSize(t[0], t[1]).setLocale("es-CO"));
                Page p = nuevaPagina(contexto);
                if (modo.equals("usuario")) {
                    p.navigate(direccionDeSesion(sub, "/app"));
                } else if (modo.equals("admin")) {
                    p.navigate(direccionDeSesion(subAdmin, "/admin"));
                }
                List<String> rutas = modo.equals("publica") ? publicas : modo.equals("usuario") ? deUsuario : deAdmin;
                for (String ruta : rutas) {
                    p.navigate(base() + ruta);
                    revisar(p, ruta, ancho, hallazgos);
                }
            }
        }
        System.out.println("HALLAZGOS>>>\n" + String.join("\n", hallazgos) + "\n<<<HALLAZGOS");
        org.assertj.core.api.Assertions.assertThat(hallazgos).as("hallazgos de la auditoría").isEmpty();
    }

    @Test
    @DisplayName("Una acción administrativa destructiva se confirma con estilo de peligro y su resultado se anuncia tras recargar")
    void accionDestructivaConfirmaYAnuncia() {
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        String subAdmin = subNuevo();
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora Avisos",
                "adm-av-" + subAdmin.substring(subAdmin.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        String id = repositorioUsuarios.findBySub(sub).orElseThrow().id().toString();
        Page admin = nuevaPagina(nuevoContexto());
        admin.navigate(direccionDeSesion(subAdmin, "/admin/usuarios/" + id));
        admin.waitForURL(base() + "/admin/usuarios/" + id);

        admin.locator("[data-accion=suspender]").click();
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(admin.locator("#dialogo-confirmar")).isVisible();
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(admin.locator("#confirmar-aceptar")).hasClass(java.util.regex.Pattern.compile(".*btn-peligro.*"));
        admin.locator("#confirmar-aceptar").click();
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(admin.locator("#estado-accion")).containsText("Cuenta suspendida.");
        admin.waitForLoadState();
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(admin.locator("#estado-accion")).containsText("Cuenta suspendida.");
    }
}
