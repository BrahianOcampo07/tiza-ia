package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.RespuestaIa;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TokensE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String pantalla) {
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
        org.assertj.core.api.Assertions.assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", pantalla).isEmpty();
    }

    private void respondeConUso(long entrada, long salida) {
        doReturn(new RespuestaIa("Respuesta con métricas reales", entrada, salida, "modelo-e2e")).when(clienteIa)
                .consultarConUso(anyList(), anyString());
    }

    @Test
    @DisplayName("El usuario recibe el aviso al 80 % (que puede ocultar) y al agotar el cupo (que no se oculta) y el servidor bloquea la consulta")
    void avisosYBloqueoEnLaConsulta() {
        iniciarSesion(pagina, subNuevo());
        respondeConUso(70_000, 12_000);
        pagina.locator("#texto").fill("Primera consulta de gran tamaño");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));

        assertThat(pagina.locator("#aviso-tokens")).isVisible();
        assertThat(pagina.locator("#aviso-tokens-texto")).containsText("82 %");
        sinViolaciones(pagina, "consulta con aviso de tokens");

        pagina.locator("#aviso-tokens-cerrar").click();
        assertThat(pagina.locator("#aviso-tokens")).isHidden();
        pagina.reload();
        assertThat(pagina.locator("#aviso-tokens")).isHidden();

        respondeConUso(10_000, 9_000);
        pagina.locator("#texto").fill("Segunda consulta que agota el cupo");
        pagina.locator("#boton-enviar").click();
        assertThat(pagina.locator("#aviso-tokens-texto")).containsText("Agotaste tus tokens");
        assertThat(pagina.locator("#aviso-tokens-cerrar")).isHidden();

        pagina.locator("#texto").fill("Tercera consulta sin cupo");
        pagina.locator("#boton-enviar").click();
        assertThat(pagina.locator("#lista-mensajes [role=alert]")).containsText("Agotaste los tokens");
        pagina.navigate(base() + "/app");
        assertThat(pagina.locator("#barra-lateral a[href*='/app/c/']").first()).isVisible();
        pagina.navigate(base() + "/app/suscripcion");
        assertThat(pagina.locator("#tokens-porcentaje")).hasText("100");
        assertThat(pagina.locator("#aviso-tokens-ciclo")).containsText("Agotaste");
        sinViolaciones(pagina, "suscripción con consumo agotado");
    }

    @Test
    @DisplayName("La administración ve el consumo, concede tokens adicionales a una persona y queda en el historial")
    void administracionConcedeTokens() {
        String sub = subNuevo();
        iniciarSesion(pagina, sub);
        respondeConUso(300, 200);
        pagina.locator("#texto").fill("Consulta para que haya consumo");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/[0-9a-f-]{36}"));
        String nombre = repositorioUsuarios.findBySub(sub).orElseThrow().nombre();

        String subAdmin = subNuevo();
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora Tokens E2E",
                "adm-tk-" + subAdmin.substring(subAdmin.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        Page admin = nuevaPagina(nuevoContexto());
        admin.navigate(direccionDeSesion(subAdmin, "/admin/tokens"));
        admin.waitForURL(base() + "/admin/tokens");

        assertThat(admin.locator("#kpi-entrada")).not().hasText("—");
        admin.locator("#buscar-usuario").fill(nombre);
        com.microsoft.playwright.Locator fila = admin.locator("#cuerpo-usuarios tr:has-text('" + nombre + "')");
        assertThat(fila).containsText("100.000");
        sinViolaciones(admin, "tokens de administración");

        fila.getByText("Conceder tokens").click();
        assertThat(admin.locator("#dialogo-tokens")).isVisible();
        sinViolaciones(admin, "diálogo de tokens adicionales");
        admin.locator("#tokens-cantidad").fill("0");
        admin.locator("#formulario-tokens button[type=submit]").click();
        assertThat(admin.locator("#error-tokens")).containsText("entre 1 y 10.000.000");

        admin.locator("#tokens-cantidad").fill("5000");
        admin.locator("#tokens-nota").fill("Ampliación por caso urgente");
        admin.locator("#formulario-tokens button[type=submit]").click();
        assertThat(admin.locator("#estado-accion")).containsText("Se concedieron 5.000 tokens");
        assertThat(admin.locator("#cuerpo-usuarios tr:has-text('" + nombre + "')")).containsText("105.000");
        assertThat(admin.locator("#cuerpo-movimientos tr:has-text('" + nombre + "')").first()).containsText("Tokens adicionales");

        pagina.navigate(base() + "/app/suscripcion");
        assertThat(pagina.locator("#tokens-usados")).hasText("500");
        assertThat(pagina.locator("#tokens-limite")).hasText("105.000");
    }
}
