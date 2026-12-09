package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdministracionSaasE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String pantalla) {
        assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", pantalla).isEmpty();
    }

    private Page entrarComoAdmin() {
        String sub = subNuevo();
        repositorioUsuarios.save(new Usuario(sub, "Administradora E2E", "admin-e2e-" + sub.substring(sub.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        Page admin = nuevaPagina(nuevoContexto());
        admin.navigate(direccionDeSesion(sub, "/admin"));
        admin.waitForURL(base() + "/admin");
        return admin;
    }

    @Test
    @DisplayName("El administrador suspende una cuenta desde su detalle (con confirmación) y la persona pierde el acceso al recargar; al reactivarla vuelve")
    void suspenderYReactivarDesdeLaInterfaz() {
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        String correo = repositorioUsuarios.findBySub(sub).orElseThrow().correo();

        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/usuarios");
        admin.locator("#filtro-q").fill(correo);
        admin.locator("form[role=search] button[type=submit]").click();
        admin.locator("#tabla-usuarios tbody tr").first().getByText("Gestionar").click();
        admin.waitForURL(Pattern.compile(".*/admin/usuarios/.+"));
        assertThat(admin.locator("#estado-cuenta").innerText()).isEqualTo("Activa");

        admin.getByText("Suspender cuenta").click();
        assertThat(admin.locator("#dialogo-confirmar").isVisible()).isTrue();
        sinViolaciones(admin, "diálogo de confirmación");
        admin.locator("#confirmar-aceptar").click();
        admin.locator("#estado-cuenta:has-text('Suspendida')").waitFor();

        pagina.reload();
        pagina.waitForURL(Pattern.compile(".*/login\\?suspendida"));
        assertThat(pagina.locator("#aviso-suspendida").innerText()).contains("suspendida");

        admin.getByText("Reactivar cuenta").click();
        admin.locator("#confirmar-aceptar").click();
        admin.locator("#estado-cuenta:has-text('Activa')").waitFor();
        pagina.navigate(direccionDeSesion(sub, "/app"));
        pagina.waitForURL(base() + "/app");
    }

    @Test
    @DisplayName("La persona solicita un plan, la administración lo activa y el cambio se ve en su suscripción")
    void solicitudYActivacion() {
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        pagina.navigate(base() + "/app/suscripcion");
        assertThat(pagina.locator("#nombre-plan").innerText()).isEqualTo("Gratuito");
        assertThat(pagina.locator("#consultas-usadas").innerText()).isEqualTo("0");
        sinViolaciones(pagina, "suscripción del usuario");

        pagina.locator("[data-solicitar][aria-label='Solicitar este plan: Básico']").click();
        pagina.locator("#solicitud-pendiente").waitFor();
        assertThat(pagina.locator("#solicitud-pendiente").innerText()).contains("Básico");

        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/suscripciones?estado=PENDIENTE");
        sinViolaciones(admin, "suscripciones");
        admin.locator("#tabla-suscripciones tbody tr:has-text('" + repositorioUsuarios.findBySub(sub).orElseThrow().correo() + "')")
                .getByText("Activar").click();
        admin.locator("#confirmar-aceptar").click();
        admin.locator("#tabla-suscripciones tbody tr:has-text('" + repositorioUsuarios.findBySub(sub).orElseThrow().correo() + "')")
                .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.DETACHED));

        pagina.navigate(base() + "/app/suscripcion");
        assertThat(pagina.locator("#nombre-plan").innerText()).isEqualTo("Básico");
        assertThat(pagina.locator("#estado-suscripcion").innerText()).isEqualTo("Activa");
        assertThat(pagina.locator("#solicitud-pendiente").count()).isZero();
    }

    @Test
    @DisplayName("El administrador crea un plan desde el diálogo y aparece en la página pública de planes")
    void crearPlanDesdeLaInterfaz() {
        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/suscripciones?pestana=planes");
        admin.locator("#boton-nuevo-plan").click();
        assertThat(admin.locator("#dialogo-plan").isVisible()).isTrue();
        sinViolaciones(admin, "diálogo de plan");
        String nombre = "Plan E2E " + System.nanoTime() % 100000;
        admin.locator("#plan-nombre").fill(nombre);
        admin.locator("#plan-descripcion").fill("Plan creado por la prueba de extremo a extremo.");
        admin.locator("#plan-precio").fill("12345");
        admin.locator("#plan-limite").fill("40");
        admin.locator("#plan-beneficios").fill("Primer beneficio\nSegundo beneficio");
        admin.locator("#formulario-plan button[type=submit]").click();
        admin.locator("#lista-planes:has-text('" + nombre + "')").waitFor();

        pagina.navigate(base() + "/planes");
        assertThat(pagina.locator("main").innerText()).contains(nombre, "$12.345", "40 consultas por mes", "Segundo beneficio");
    }

    @Test
    @DisplayName("Un error del servidor (nombre de plan repetido) se muestra en el diálogo, sin cerrarlo")
    void errorDePlanEnElDialogo() {
        Page admin = entrarComoAdmin();
        admin.navigate(base() + "/admin/suscripciones?pestana=planes");
        admin.locator("#boton-nuevo-plan").click();
        admin.locator("#plan-nombre").fill("Básico");
        admin.locator("#plan-descripcion").fill("Repetido");
        admin.locator("#plan-precio").fill("1000");
        admin.locator("#plan-limite").fill("10");
        admin.locator("#formulario-plan button[type=submit]").click();
        admin.locator("#error-plan:has-text('Ya existe un plan')").waitFor();
        assertThat(admin.locator("#dialogo-plan").isVisible()).isTrue();
    }

    @Test
    @DisplayName("Las pantallas administrativas no desbordan en móvil y el menú se abre")
    void administracionEnMovil() {
        Page admin = entrarComoAdmin();
        admin.setViewportSize(320, 700);
        for (String ruta : List.of("/admin", "/admin/usuarios", "/admin/suscripciones", "/admin/suscripciones?pestana=planes", "/admin/tokens", "/admin/auditoria")) {
            admin.navigate(base() + ruta);
            Object ofensores = admin.evaluate("[...document.querySelectorAll('main *')].filter(e => e.getBoundingClientRect().right > window.innerWidth + 1"
                    + " && !e.closest('[role=region]')).slice(0, 5).map(e => e.tagName + '#' + e.id + '.' + String(e.className).slice(0, 50)).join(' | ')");
            assertThat((Boolean) admin.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).as("sin desborde en " + ruta + " (elementos: " + ofensores + ")").isTrue();
        }
        admin.navigate(base() + "/admin");
        admin.locator("#boton-menu").click();
        admin.locator("#barra-lateral").waitFor();
        assertThat(admin.locator("#barra-lateral nav a").count()).isEqualTo(5);
    }
}
