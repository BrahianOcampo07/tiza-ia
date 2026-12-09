package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ventana «Plan y ajustes»: se abre sin cambiar de página, muestra el plan y guarda preferencias que se aplican. */
class AjustesE2ETest extends E2EBase {

    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void abrir() {
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes")).click();
        assertThat(pagina.locator("#dialogo-ajustes")).isVisible();
    }

    private void sinViolaciones(String estado) {
        pagina.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(pagina).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", estado).isEmpty();
    }

    private void pestana(String nombre) {
        pagina.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName(nombre)).click();
    }

    @Test
    @DisplayName("El botón abre la ventana sin cambiar de página; muestra el plan, se maneja con teclado y devuelve el foco")
    void abreMuestraPlanYCierra() {
        iniciarSesion(pagina, subNuevo());
        abrir();
        org.assertj.core.api.Assertions.assertThat(pagina.url()).endsWith("/app");
        assertThat(pagina.locator("#ajustes-suscripcion")).hasAttribute("aria-busy", "false");
        assertThat(pagina.locator("#panel-ajustes-suscripcion")).isVisible();
        assertThat(pagina.locator("#ajustes-suscripcion")).not().containsText("Cargando");
        sinViolaciones("ventana de ajustes: suscripción");

        // Pestañas con flechas.
        pagina.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Suscripción")).focus();
        pagina.keyboard().press("ArrowDown");
        assertThat(pagina.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Apariencia"))).hasAttribute("aria-selected", "true");
        assertThat(pagina.locator("#panel-ajustes-apariencia")).isVisible();
        sinViolaciones("ventana de ajustes: apariencia");
        pestana("Preferencias");
        sinViolaciones("ventana de ajustes: preferencias");
        pestana("Cuenta");
        assertThat(pagina.locator("#panel-ajustes-cuenta")).isVisible();
        assertThat(pagina.locator("#ajustes-cuenta")).hasAttribute("aria-busy", "false");
        assertThat(pagina.locator("#nombre")).isVisible();
        sinViolaciones("ventana de ajustes: cuenta");

        pagina.keyboard().press("Escape");
        assertThat(pagina.locator("#dialogo-ajustes")).isHidden();
        assertThat(pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Plan y ajustes"))).isFocused();
    }

    @Test
    @DisplayName("Las preferencias se aplican al instante, persisten al recargar y se pueden restablecer")
    void preferenciasSeAplicanYPersisten() {
        iniciarSesion(pagina, subNuevo());
        abrir();
        pestana("Apariencia");
        pagina.getByLabel("Grande").check();
        pagina.getByLabel("Compacta").check();
        pestana("Preferencias");
        pagina.getByRole(AriaRole.SWITCH, new Page.GetByRoleOptions().setName("Reducir animaciones")).check();
        assertThat(pagina.locator("html")).hasAttribute("data-texto", "grande");
        assertThat(pagina.locator("html")).hasAttribute("data-densidad", "compacta");
        assertThat(pagina.locator("html")).hasAttribute("data-movimiento", "reducido");

        pagina.reload();
        assertThat(pagina.locator("html")).hasAttribute("data-texto", "grande");
        abrir();
        pestana("Apariencia");
        assertThat(pagina.getByLabel("Grande")).isChecked();

        pestana("Preferencias");
        pagina.getByText("Restablecer valores").click();
        assertThat(pagina.locator("html")).not().hasAttribute("data-texto", Pattern.compile(".+"));
        assertThat(pagina.locator("html")).not().hasAttribute("data-movimiento", Pattern.compile(".+"));
    }

    @Test
    @DisplayName("Con «Ctrl + Enter», Enter inserta un salto de línea y Ctrl + Enter envía la consulta")
    void envioConCtrlEnter() {
        iniciarSesion(pagina, subNuevo());
        abrir();
        pestana("Preferencias");
        pagina.getByLabel("Ctrl + Enter").check();
        pagina.keyboard().press("Escape");

        pagina.locator("#texto").fill("Primera línea");
        pagina.locator("#texto").press("Enter");
        org.assertj.core.api.Assertions.assertThat(pagina.url()).endsWith("/app"); // no se envió
        pagina.locator("#texto").pressSequentially("segunda");
        org.assertj.core.api.Assertions.assertThat(pagina.locator("#texto").inputValue()).isEqualTo("Primera línea\nsegunda");
        pagina.locator("#texto").press("Control+Enter");
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
        assertThat(pagina.locator("[data-mensaje-usuario]")).containsText("segunda");
    }

    @Test
    @DisplayName("La opción «Suscripción» del menú de cuenta abre la misma ventana")
    void desdeElMenuDeCuenta() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#boton-cuenta").click();
        pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Suscripción")).click();
        assertThat(pagina.locator("#dialogo-ajustes")).isVisible();
        org.assertj.core.api.Assertions.assertThat(pagina.url()).endsWith("/app");
    }

    @Test
    @DisplayName("Perfil y suscripción viven en la misma ventana: /app/perfil la abre en «Cuenta», se guarda sin salir y se puede solicitar un plan")
    void perfilYSuscripcionEnLaVentana() {
        iniciarSesion(pagina, subNuevo());
        pagina.navigate(base() + "/app/perfil");
        assertThat(pagina.locator("#dialogo-ajustes")).isVisible();
        assertThat(pagina.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Cuenta"))).hasAttribute("aria-selected", "true");
        org.assertj.core.api.Assertions.assertThat(pagina.url()).endsWith("/app"); // la dirección queda limpia

        pagina.locator("#nombre").fill("Rectora Unificada");
        pagina.locator("#institucion").fill("Colegio de la Ventana");
        pagina.locator("#boton-guardar").click();
        assertThat(pagina.locator("#estado-perfil")).hasText("Cambios guardados.");
        sinViolaciones("cuenta con el perfil guardado");

        pestana("Suscripción");
        assertThat(pagina.locator("#nombre-plan")).hasText("Gratuito");
        pagina.locator("[data-solicitar][aria-label='Solicitar este plan: Básico']").click();
        assertThat(pagina.locator("#solicitud-pendiente")).isVisible();
        assertThat(pagina.locator("#estado-accion")).containsText("Solicitud enviada.");
        sinViolaciones("suscripción con una solicitud pendiente");
        pagina.locator("#cancelar-solicitud").click();
        assertThat(pagina.locator("#estado-accion")).containsText("Solicitud cancelada.");
        org.assertj.core.api.Assertions.assertThat(pagina.url()).endsWith("/app"); // nunca salió de la aplicación
    }
}
