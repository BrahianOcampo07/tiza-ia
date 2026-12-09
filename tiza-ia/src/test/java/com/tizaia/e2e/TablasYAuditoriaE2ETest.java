package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ordenar y paginar las tablas de administración, y consultar la auditoría con el teclado y el ratón. */
class TablasYAuditoriaE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String estado) {
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", estado).isEmpty();
    }

    private Page entrarComoAdmin() {
        String sub = subNuevo();
        repositorioUsuarios.save(new Usuario(sub, "Administradora Tablas", "admin-tablas-" + sub.substring(sub.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        Page admin = nuevaPagina(nuevoContexto());
        admin.navigate(direccionDeSesion(sub, "/admin"));
        admin.waitForURL(base() + "/admin");
        return admin;
    }

    @Test
    @DisplayName("Usuarios: se ordena con un clic en la cabecera (y se invierte con otro), se pagina y los filtros se conservan")
    void usuariosOrdenarYPaginar() {
        String marca = "Tabla" + UUID.randomUUID().toString().substring(0, 6);
        for (int i = 1; i <= 12; i++) {
            String sub = subNuevo();
            repositorioUsuarios.save(new Usuario(sub, marca + " %02d".formatted(i), "t-" + i + "-" + sub.substring(sub.length() - 6) + "@ejemplo.invalid", Rol.USUARIO));
        }
        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/usuarios?q=" + marca);
        assertThat(admin.locator("#tabla-usuarios tbody tr")).hasCount(10);
        assertThat(admin.locator("nav.paginacion")).containsText("Mostrando 1–10 de 12");

        // Un clic: ascendente; otro: descendente. Con teclado también (es un enlace).
        admin.locator("#tabla-usuarios th", new Page.LocatorOptions().setHasText("Nombre")).getByRole(AriaRole.LINK).click();
        assertThat(admin.locator("#tabla-usuarios th[aria-sort=ascending]")).hasCount(1);
        assertThat(admin.locator("#tabla-usuarios tbody tr").first()).containsText(marca + " 01");
        admin.locator("#tabla-usuarios th[aria-sort=ascending] a").focus();
        admin.keyboard().press("Enter");
        assertThat(admin.locator("#tabla-usuarios th[aria-sort=descending]")).hasCount(1);
        assertThat(admin.locator("#tabla-usuarios tbody tr").first()).containsText(marca + " 12");
        sinViolaciones(admin, "usuarios ordenados");

        admin.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Siguiente")).click();
        admin.waitForURL(Pattern.compile(".*pagina=2.*"));
        assertThat(admin.locator("#tabla-usuarios tbody tr")).hasCount(2);
        assertThat(admin.locator("nav.paginacion")).containsText("Página 2 de 2");
        org.assertj.core.api.Assertions.assertThat(admin.url()).contains("q=" + marca).contains("orden=nombre").contains("dir=desc");

        // Cambiar el tamaño vuelve a la primera página y conserva el orden.
        admin.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Mostrar 25 filas por página")).click();
        assertThat(admin.locator("#tabla-usuarios tbody tr")).hasCount(12);
        assertThat(admin.locator("nav.paginacion")).containsText("Página 1 de 1");
        assertThat(admin.locator("#tabla-usuarios th[aria-sort=descending]")).hasCount(1);
    }

    @Test
    @DisplayName("Auditoría: una suspensión hecha desde la interfaz aparece con su autor, se puede filtrar y la vista no tiene violaciones de accesibilidad")
    void auditoriaRegistraYFiltra() {
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        String correo = repositorioUsuarios.findBySub(sub).orElseThrow().correo();

        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/usuarios?q=" + correo);
        admin.locator("#tabla-usuarios tbody tr").first().getByText("Gestionar").click();
        admin.getByText("Suspender cuenta").click();
        admin.locator("#confirmar-aceptar").click();
        admin.locator("#estado-cuenta:has-text('Suspendida')").waitFor();

        admin.navigate(base() + "/admin/auditoria");
        assertThat(admin.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Auditoría"))).isVisible();
        admin.locator("#filtro-q").fill(correo);
        admin.locator("#filtro-accion").selectOption("USUARIO_SUSPENDIDO");
        admin.locator("form[role=search] button[type=submit]").click();
        assertThat(admin.locator("#tabla-auditoria tbody tr")).hasCount(1);
        assertThat(admin.locator("#tabla-auditoria tbody tr")).containsText("Suspensión de usuario");
        assertThat(admin.locator("#tabla-auditoria tbody tr")).containsText("admin-tablas-");
        assertThat(admin.locator("#tabla-auditoria tbody tr")).containsText(correo);
        sinViolaciones(admin, "auditoría con resultados");

        admin.locator("#filtro-accion").selectOption("PLAN_CREADO");
        admin.locator("form[role=search] button[type=submit]").click();
        assertThat(admin.locator("#tabla-auditoria tbody")).containsText("No hay registros que coincidan");
        sinViolaciones(admin, "auditoría sin resultados");

        // La navegación lateral la marca como sección actual.
        assertThat(admin.locator("#barra-lateral a[aria-current=page]")).containsText("Auditoría");
    }

    @Test
    @DisplayName("Móvil: las tablas y la paginación de administración no desbordan la página a 375 px")
    void sinDesbordeEnMovil() {
        Page admin = entrarComoAdmin();
        admin.setViewportSize(375, 800);
        for (String ruta : List.of("/admin/usuarios", "/admin/suscripciones", "/admin/auditoria")) {
            admin.navigate(base() + ruta);
            Boolean desborda = (Boolean) admin.evaluate("() => document.documentElement.scrollWidth > document.documentElement.clientWidth + 1");
            org.assertj.core.api.Assertions.assertThat(desborda).as("desborde horizontal en %s", ruta).isFalse();
            assertThat(admin.locator("nav.paginacion")).isVisible();
        }
    }

    @Test
    @DisplayName("Tokens: las tablas de cupo y movimientos se ordenan con botones y muestran su paginación")
    void tokensOrdenables() {
        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/tokens");
        assertThat(admin.locator("nav.paginacion")).hasCount(2);
        var cabecera = admin.locator("th[data-orden=nombre] button");
        cabecera.click();
        assertThat(admin.locator("th[data-orden=nombre]")).hasAttribute("aria-sort", "ascending");
        admin.locator("th[data-orden=nombre] button").click();
        assertThat(admin.locator("th[data-orden=nombre]")).hasAttribute("aria-sort", "descending");
        sinViolaciones(admin, "tokens con tablas ordenables");
    }
}
