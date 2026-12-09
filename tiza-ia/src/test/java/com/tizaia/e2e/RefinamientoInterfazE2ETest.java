package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Refinamiento de la interfaz: sugerencias 2 × 2, aviso de perfil, renombrar, barra de administración agrupada, compositor. */
class RefinamientoInterfazE2ETest extends E2EBase {

    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String estado) {
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", estado).isEmpty();
    }

    @Test
    @DisplayName("Las cuatro sugerencias forman una cuadrícula simétrica 2 × 2 con tarjetas del mismo tamaño")
    void sugerenciasEnCuadricula() {
        iniciarSesion(pagina, subNuevo());
        pagina.setViewportSize(1280, 800);
        pagina.navigate(base() + "/app");
        var tarjetas = pagina.locator("[data-ejemplo]");
        assertThat(tarjetas).hasCount(4);
        assertThat(tarjetas.nth(3)).containsText("Convivencia escolar");
        @SuppressWarnings("unchecked")
        List<List<Number>> cajas = (List<List<Number>>) pagina.evaluate(
                "() => [...document.querySelectorAll('[data-ejemplo]')].map(e => { const r = e.getBoundingClientRect(); return [r.x, r.y, r.width, r.height]; })");
        double x0 = cajas.get(0).get(0).doubleValue(), x1 = cajas.get(1).get(0).doubleValue();
        org.assertj.core.api.Assertions.assertThat(cajas.get(1).get(1).doubleValue()).isEqualTo(cajas.get(0).get(1).doubleValue()); // misma fila
        org.assertj.core.api.Assertions.assertThat(cajas.get(2).get(0).doubleValue()).isEqualTo(x0);                                  // misma columna
        org.assertj.core.api.Assertions.assertThat(cajas.get(3).get(0).doubleValue()).isEqualTo(x1);
        org.assertj.core.api.Assertions.assertThat(cajas.get(2).get(1).doubleValue()).isGreaterThan(cajas.get(0).get(1).doubleValue());
        for (var c : cajas) {
            org.assertj.core.api.Assertions.assertThat(c.get(2).doubleValue()).isEqualTo(cajas.get(0).get(2).doubleValue());
        }
        sinViolaciones(pagina, "sugerencias 2 × 2");
        pagina.setViewportSize(375, 740);
        org.assertj.core.api.Assertions.assertThat(((Number) pagina.evaluate("() => document.documentElement.scrollWidth - window.innerWidth")).intValue()).as("desborde en móvil").isLessThanOrEqualTo(0);
    }

    @Test
    @DisplayName("Renombrar desde el menú de la conversación: valida, guarda y persiste; el icono reemplaza al punto")
    void renombrarConversacion() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Consulta para renombrar");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
        assertThat(pagina.locator("#barra-lateral .icono-conversacion").first()).isVisible();

        pagina.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Opciones de la consulta Consulta para renombrar")).click();
        pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Renombrar")).click();
        assertThat(pagina.locator("#dialogo-renombrar")).isVisible();
        assertThat(pagina.locator("#renombrar-nombre")).hasValue("Consulta para renombrar");
        sinViolaciones(pagina, "diálogo de renombrar");

        pagina.locator("#renombrar-nombre").fill("   ");
        pagina.locator("#renombrar-aceptar").click();
        assertThat(pagina.locator("#renombrar-error")).containsText("Escribe un nombre");
        assertThat(pagina.locator("#dialogo-renombrar")).isVisible(); // no se cierra con un error

        pagina.locator("#renombrar-nombre").fill("Debido proceso — caso del grado 9");
        pagina.locator("#renombrar-aceptar").click();
        assertThat(pagina.locator("#aviso-historial")).hasText("Conversación renombrada.");
        assertThat(pagina.locator("#barra-lateral a[href*='/app/c/']").first()).containsText("Debido proceso — caso del grado 9");
        pagina.reload();
        assertThat(pagina.locator("#barra-lateral a[href*='/app/c/']").first()).containsText("Debido proceso — caso del grado 9");
    }

    @Test
    @DisplayName("El campo de consulta es más compacto y mantiene estados de foco legibles")
    void compositorCompacto() {
        iniciarSesion(pagina, subNuevo());
        pagina.setViewportSize(1280, 800);
        pagina.navigate(base() + "/app");
        Number alto = (Number) pagina.evaluate("() => document.querySelector('.compositor').getBoundingClientRect().height");
        org.assertj.core.api.Assertions.assertThat(alto.doubleValue()).as("alto del compositor").isLessThan(125);
        String fondo = (String) pagina.evaluate("() => getComputedStyle(document.querySelector('.compositor')).backgroundImage");
        org.assertj.core.api.Assertions.assertThat(fondo).as("sin degradado").isEqualTo("none");
        pagina.locator("#texto").focus();
        pagina.waitForFunction("() => getComputedStyle(document.querySelector('.compositor')).boxShadow.includes('rgba(91, 203, 120')");
        String sombra = (String) pagina.evaluate("() => getComputedStyle(document.querySelector('.compositor')).boxShadow");
        org.assertj.core.api.Assertions.assertThat(sombra).as("anillo de foco visible").contains("rgba(91, 203, 120");
    }

    @Test
    @DisplayName("La barra de administración agrupa los módulos, se contrae y la separación de roles se mantiene")
    void barraDeAdministracion() {
        String sub = subNuevo();
        repositorioUsuarios.save(new Usuario(sub, "Administradora Barra", "adm-ba-" + sub.substring(sub.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        Page admin = nuevaPagina(nuevoContexto(new Browser.NewContextOptions().setViewportSize(1280, 800)));
        admin.navigate(direccionDeSesion(sub, "/admin"));
        assertThat(admin.locator("#grupo-gestion")).hasText("Gestión");
        assertThat(admin.locator("#grupo-ia")).hasText("Recursos de IA");
        assertThat(admin.locator("#barra-lateral [aria-current=page]")).hasCount(1);
        assertThat(admin.locator("#barra-lateral [aria-current=page]")).containsText("Panel general");
        sinViolaciones(admin, "panel con barra agrupada");

        admin.locator("#boton-plegar").click();
        assertThat(admin.locator("#barra-lateral")).hasAttribute("data-colapsada", "true");
        admin.waitForFunction("() => document.getElementById('barra-lateral').getBoundingClientRect().width < 100");
        admin.locator("#boton-plegar").click();
        admin.waitForFunction("() => document.getElementById('barra-lateral').getBoundingClientRect().width > 200");
        assertThat(admin.locator("#grupo-gestion")).isVisible();

        // Una persona sin permiso no ve ni alcanza el entorno administrativo (el control es del servidor).
        iniciarSesion(pagina, subNuevo());
        pagina.navigate(base() + "/admin");
        assertThat(pagina.locator("#grupo-gestion")).hasCount(0);
    }
}
