package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** «Guía de uso»: se abre desde la plataforma, cumple la política de contenido y muestra lo propio de cada rol. */
class GuiaDeUsoE2ETest extends E2EBase {

    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    @Autowired
    private RepositorioUsuarios repositorioUsuarios;

    private void comprobarGuia(Page p) {
        assertThat(p).hasTitle("Manual de usuario · Tiza IA");
        assertThat(p.locator("#inicio h1")).isVisible();
        // La hoja de estilos y el script propios cargaron.
        assertThat(p.locator("#lateral")).hasCSS("position", "fixed");
        p.evaluate("location.hash = 'perfil'");
        assertThat(p.locator("article#perfil")).isVisible();
        p.waitForFunction("() => [...document.querySelectorAll('article.activo img')].every(i => { i.loading = 'eager'; return i.complete && i.naturalWidth > 0; })");
        var pantalla = p.locator("article#perfil .pantalla").first();
        pantalla.locator(".pin").first().click();
        assertThat(pantalla.locator(".punto").first()).hasAttribute("aria-pressed", "true");
        org.assertj.core.api.Assertions.assertThat((String) pantalla.locator(".zona.ver").evaluate("z => z.style.width")).endsWith("%");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations()).isEmpty();
    }

    @Test
    @DisplayName("Desde «Plan y ajustes» la guía se abre en otra pestaña, sin la parte de administración y sin perder el borrador")
    void usuario() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Borrador sin enviar");
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes")).click();
        var enlace = pagina.locator("#dialogo-ajustes .ajustes-guia");
        assertThat(enlace).isVisible();

        Page nueva = pagina.waitForPopup(enlace::click);
        nueva.waitForURL(base() + "/guia");
        assertThat(nueva.locator("#inicio h1")).isVisible();
        assertThat(pagina.locator("#texto")).hasValue("Borrador sin enviar");

        // En una página vigilada, para detectar violaciones de la política de contenido.
        pagina.navigate(base() + "/guia");
        assertThat(pagina.locator("article#auditoria")).hasCount(0);
        comprobarGuia(pagina);
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Volver a Tiza IA")).click();
        pagina.waitForURL(base() + "/app");
    }

    @Test
    @DisplayName("La administración abre la guía desde el menú de cuenta y ve también sus temas")
    void administrador() {
        String sub = subNuevo();
        repositorioUsuarios.save(new Usuario(sub, "Administradora Guía",
                "adm-guia-" + sub.substring(sub.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        pagina.navigate(direccionDeSesion(sub, "/admin"));
        pagina.locator("#boton-cuenta").click();
        var opcion = pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Guía de uso"));
        assertThat(opcion).isVisible();
        pagina.waitForPopup(opcion::click).waitForURL(base() + "/guia");

        pagina.navigate(base() + "/guia");
        assertThat(pagina.locator("article#auditoria")).hasCount(1);
        comprobarGuia(pagina);
    }

    @Test
    @DisplayName("Sin sesión la guía no se entrega")
    void sinSesion() {
        var respuesta = pagina.request().get(base() + "/guia", com.microsoft.playwright.options.RequestOptions.create().setMaxRedirects(0));
        org.assertj.core.api.Assertions.assertThat(respuesta.status()).isEqualTo(302);
    }
}
