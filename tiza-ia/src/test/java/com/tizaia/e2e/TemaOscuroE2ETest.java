package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ColorScheme;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tema oscuro: preferencia (sistema, claro, oscuro), persistencia sin parpadeo y contraste medido con axe-core. */
class TemaOscuroE2ETest extends E2EBase {

    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void esperarReposo(Page p) {
        p.waitForLoadState();
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
    }

    private void sinViolaciones(Page p, String estado, List<String> hallazgos) {
        esperarReposo(p);
        for (var v : new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations()) {
            hallazgos.add(estado + " axe " + v.getId() + " [" + v.getImpact() + "]: "
                    + v.getNodes().stream().limit(3).map(n -> n.getHtml().replaceAll("\\s+", " ")).map(h -> h.substring(0, Math.min(h.length(), 140)))
                    .collect(Collectors.joining(" || ")));
        }
    }

    private String fondoDelCuerpo(Page p) {
        return (String) p.evaluate("() => getComputedStyle(document.body).backgroundColor");
    }

    @Test
    @DisplayName("«Sistema» sigue al dispositivo; «Claro» y «Oscuro» lo imponen, persisten al recargar y no parpadean")
    void preferenciaDeTema() {
        var contexto = nuevoContexto(new Browser.NewContextOptions().setColorScheme(ColorScheme.DARK));
        Page p = nuevaPagina(contexto);
        iniciarSesion(p, subNuevo());
        assertThat(p.locator("html")).hasAttribute("data-tema", "oscuro"); // sistema + dispositivo oscuro
        org.assertj.core.api.Assertions.assertThat(fondoDelCuerpo(p)).isEqualTo("rgb(16, 21, 18)");

        p.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes")).click();
        p.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Apariencia")).click();
        assertThat(p.locator("input[name=tema][value=sistema]")).isChecked();

        p.locator("input[name=tema][value=claro]").check();
        assertThat(p.locator("html")).not().hasAttribute("data-tema", Pattern.compile(".+"));
        org.assertj.core.api.Assertions.assertThat(fondoDelCuerpo(p)).isEqualTo("rgb(251, 250, 246)");
        p.reload();
        assertThat(p.locator("html")).not().hasAttribute("data-tema", Pattern.compile(".+")); // se aplica antes de pintar

        // «Sistema» reacciona a un cambio del dispositivo mientras la página está abierta.
        p.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes")).click();
        p.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Apariencia")).click();
        p.locator("input[name=tema][value=sistema]").check();
        assertThat(p.locator("html")).hasAttribute("data-tema", "oscuro");
        p.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.LIGHT));
        assertThat(p.locator("html")).not().hasAttribute("data-tema", Pattern.compile(".+"));

        p.locator("input[name=tema][value=oscuro]").check();
        p.reload();
        assertThat(p.locator("html")).hasAttribute("data-tema", "oscuro"); // aunque el dispositivo sea claro
        p.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.DARK));
        p.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.LIGHT));
        assertThat(p.locator("html")).hasAttribute("data-tema", "oscuro"); // la preferencia explícita manda
    }

    @Test
    @DisplayName("La portada y la pantalla de acceso conservan su diseño aunque el dispositivo sea oscuro")
    void publicasSinTema() {
        var contexto = nuevoContexto(new Browser.NewContextOptions().setColorScheme(ColorScheme.DARK));
        Page p = nuevaPagina(contexto);
        for (String ruta : List.of("/", "/login")) {
            p.navigate(base() + ruta);
            assertThat(p.locator("html")).not().hasAttribute("data-tema", Pattern.compile(".+"));
        }
    }

    @Test
    @DisplayName("Tema oscuro: axe sin violaciones (contraste) en conversación, ajustes, perfil, suscripción, errores y administración")
    void contrasteEnOscuro() {
        String sub = subNuevo();
        String subAdmin = subNuevo();
        iniciarSesion(pagina, sub);
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora Oscura",
                "adm-os-" + subAdmin.substring(subAdmin.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        String idUsuario = repositorioUsuarios.findBySub(sub).orElseThrow().id().toString();
        List<String> hallazgos = new ArrayList<>();

        for (int[] t : new int[][] {{1280, 800}, {375, 740}}) {
            String ancho = t[0] + "px";
            var contexto = nuevoContexto(new Browser.NewContextOptions().setViewportSize(t[0], t[1]).setLocale("es-CO").setColorScheme(ColorScheme.DARK));
            Page p = nuevaPagina(contexto);
            p.navigate(direccionDeSesion(sub, "/app"));
            assertThat(p.locator("html")).hasAttribute("data-tema", "oscuro");
            sinViolaciones(p, "consulta vacía (" + ancho + ")", hallazgos);

            // Pestaña «Armar paso a paso» y conversación con respuesta (IA simulada).
            p.locator("#pestana-armar").click();
            sinViolaciones(p, "armar paso a paso (" + ancho + ")", hallazgos);
            p.locator("#pestana-sugerencias").click();
            p.locator("#texto").fill("¿Cuál es el debido proceso antes de una sanción a un estudiante?");
            p.locator("#texto").press("Enter");
            p.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
            assertThat(p.locator("[data-mensaje-ia]").first()).isVisible();
            assertThat(p.locator("#estado-envio")).containsText("Respuesta lista");
            sinViolaciones(p, "conversación (" + ancho + ")", hallazgos);

            // Ventana de ajustes: cada sección (en móvil, el botón está dentro del menú lateral).
            if (t[0] < 1024) p.locator("#boton-menu").click();
            p.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes")).click();
            assertThat(p.locator("#ajustes-suscripcion")).hasAttribute("aria-busy", "false");
            sinViolaciones(p, "ajustes: suscripción (" + ancho + ")", hallazgos);
            for (String pestana : List.of("Apariencia", "Preferencias", "Cuenta")) {
                p.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName(pestana)).click();
                if (pestana.equals("Cuenta")) assertThat(p.locator("#ajustes-cuenta")).hasAttribute("aria-busy", "false");
                sinViolaciones(p, "ajustes: " + pestana + " (" + ancho + ")", hallazgos);
            }
            p.keyboard().press("Escape");

            for (String ruta : List.of("/planes", "/terminos", "/privacidad", "/ruta-que-no-existe")) {
                p.navigate(base() + ruta);
                sinViolaciones(p, ruta + " (" + ancho + ")", hallazgos);
            }

            Page a = nuevaPagina(nuevoContexto(new Browser.NewContextOptions().setViewportSize(t[0], t[1]).setLocale("es-CO").setColorScheme(ColorScheme.DARK)));
            a.navigate(direccionDeSesion(subAdmin, "/admin"));
            for (String ruta : List.of("/admin", "/admin/usuarios", "/admin/usuarios/" + idUsuario, "/admin/suscripciones",
                    "/admin/suscripciones?pestana=planes", "/admin/tokens", "/admin/auditoria")) {
                a.navigate(base() + ruta);
                assertThat(a.locator("html")).hasAttribute("data-tema", "oscuro");
                sinViolaciones(a, ruta + " (" + ancho + ")", hallazgos);
            }
        }
        System.out.println("HALLAZGOS-OSCURO>>>\n" + String.join("\n", hallazgos) + "\n<<<HALLAZGOS-OSCURO");
        org.assertj.core.api.Assertions.assertThat(hallazgos).as("hallazgos en tema oscuro").isEmpty();
    }
}
