package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class FlujoCompletoE2ETest extends E2EBase {
    private static final Pattern URL_DE_CONVERSACION = Pattern.compile(".*/app/c/[0-9a-f-]{36}");

    @Test
    @DisplayName("Flujo completo: consulta, continuidad del caso, historial, aislamiento entre personas y cierre de sesión")
    void flujoCompleto() {
        iniciarSesion(pagina, subNuevo());
        Locator mensajes = pagina.locator("#lista-mensajes");

        assertThat(pagina.locator("#estado-vacio")).isVisible();
        assertThat(pagina.locator("#barra-lateral")).isVisible();
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(0);

        pagina.locator("#texto").fill("¿Qué pasos debo seguir antes de una sanción?");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        String urlDeLaConversacion = pagina.url();
        assertThat(mensajes.locator("p").getByText("¿Qué pasos debo seguir antes de una sanción?")).isVisible();
        assertThat(mensajes.locator("article")).hasCount(1);
        assertThat(mensajes.locator("article")).containsText("Respuesta de prueba");
        assertThat(pagina.locator("#barra-lateral a[aria-current='page']")).containsText("¿Qué pasos debo seguir");

        pagina.locator("#texto").fill("¿Y si el estudiante es menor de edad?");
        pagina.locator("#texto").press("Enter");
        assertThat(mensajes.locator("article")).hasCount(2);
        assertThat(mensajes.getByText("¿Y si el estudiante es menor de edad?")).isVisible();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<com.tizaia.ia.Turno>> turnos = ArgumentCaptor.forClass(List.class);
        Mockito.verify(clienteIa, Mockito.atLeastOnce()).consultar(turnos.capture());
        org.assertj.core.api.Assertions.assertThat(turnos.getValue()).hasSize(3);

        pagina.reload();
        assertThat(mensajes.locator("article")).hasCount(2);

        pagina.locator("#barra-lateral").getByText("Nueva consulta").click();
        pagina.waitForURL(base() + "/app");
        assertThat(pagina.locator("#estado-vacio")).isVisible();
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(1);
        pagina.locator("#barra-lateral ul a").click();
        pagina.waitForURL(urlDeLaConversacion);

        BrowserContext otraPersona = nuevoContexto();
        Page paginaB = nuevaPagina(otraPersona);
        iniciarSesion(paginaB, subNuevo());
        assertThat(paginaB.locator("#barra-lateral ul a")).hasCount(0);
        Response respuesta = paginaB.navigate(urlDeLaConversacion);
        org.assertj.core.api.Assertions.assertThat(respuesta.status()).isEqualTo(404);
        assertThat(paginaB.locator("h1")).containsText("No encontramos esa página");

        pagina.locator("#boton-cuenta").click();
        pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Cerrar sesión")).click();
        pagina.waitForURL(base() + "/");
        esperarRedireccionALogin(pagina, () -> pagina.navigate(base() + "/app"));
    }

    @Test
    @DisplayName("Sin sesión, la zona privada redirige al inicio de sesión de Auth0 (CP-11)")
    void sinSesionRedirigeAlLogin() {
        esperarRedireccionALogin(pagina, () -> pagina.navigate(base() + "/app"));
    }

    @Test
    @DisplayName("El perfil se guarda y se conserva al recargar (RF-06)")
    void perfilSeGuardaYSeConserva() {
        iniciarSesion(pagina, subNuevo());
        pagina.navigate(base() + "/app/perfil");
        pagina.locator("#nombre").fill("Rectora de Prueba");
        pagina.locator("#institucion").fill("Colegio de Prueba");
        pagina.locator("#boton-guardar").click();
        assertThat(pagina.locator("#estado-perfil")).hasText("Cambios guardados.");

        pagina.navigate(base() + "/app/perfil");
        assertThat(pagina.locator("#nombre")).hasValue("Rectora de Prueba");
        assertThat(pagina.locator("#institucion")).hasValue("Colegio de Prueba");
    }
    @Test
    @DisplayName("El perfil valida en el navegador: marca el campo, muestra el error, no envía y enfoca el primero inválido")
    void perfilValidaEnElNavegador() {
        iniciarSesion(pagina, subNuevo());
        pagina.navigate(base() + "/app/perfil");
        pagina.locator("#nombre").fill("<script>x</script>");
        pagina.locator("#institucion").fill("Co");
        pagina.locator("#boton-guardar").click();
        assertThat(pagina.locator("#error-nombre")).containsText("solo puede incluir letras");
        assertThat(pagina.locator("#error-institucion")).containsText("al menos 3");
        assertThat(pagina.locator("#nombre")).hasAttribute("aria-invalid", "true");
        assertThat(pagina.locator("#estado-perfil")).isEmpty();
        assertThat(pagina.locator("#nombre")).isFocused();

        pagina.locator("#nombre").fill("Rectora Válida");
        assertThat(pagina.locator("#error-nombre")).isEmpty();
    }
}
