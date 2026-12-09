package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HistorialE2ETest extends E2EBase {
    private static final Pattern URL_DE_CONVERSACION = Pattern.compile(".*/app/c/[0-9a-f-]{36}");

    private void consultar(String texto) {
        pagina.locator("#texto").fill(texto);
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
    }

    private Locator opciones(String titulo) {
        return pagina.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Opciones de la consulta " + titulo));
    }

    @Test
    @DisplayName("Archivar, ver en archivadas, restaurar y eliminar con confirmación; todo persiste al recargar")
    void archivarRestaurarYEliminar() {
        iniciarSesion(pagina, subNuevo());
        consultar("Primera consulta del historial");
        pagina.locator("#barra-lateral").getByText("Nueva consulta").click();
        pagina.waitForURL(base() + "/app");
        consultar("Segunda consulta del historial");

        opciones("Segunda consulta del historial").click();
        assertThat(pagina.locator("#menu-conversacion")).isVisible();
        pagina.getByRole(com.microsoft.playwright.options.AriaRole.MENUITEM,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Archivar")).click();
        pagina.waitForURL(base() + "/app");
        assertThat(pagina.locator("#aviso-historial")).hasText("Conversación archivada.");
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(2);
        assertThat(pagina.locator("#seccion-archivadas summary")).containsText("Archivadas (1)");

        pagina.reload();
        assertThat(pagina.locator("#seccion-archivadas summary")).containsText("Archivadas (1)");
        pagina.locator("#seccion-archivadas summary").click();
        pagina.locator("#seccion-archivadas a").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        assertThat(pagina.locator("#formulario-consulta")).hasCount(0);
        assertThat(pagina.getByRole(com.microsoft.playwright.options.AriaRole.REGION,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Conversación archivada"))).isVisible();

        pagina.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Restaurar")).click();
        assertThat(pagina.locator("#formulario-consulta")).isVisible();
        assertThat(pagina.locator("#seccion-archivadas")).hasCount(0);

        opciones("Segunda consulta del historial").click();
        pagina.getByRole(com.microsoft.playwright.options.AriaRole.MENUITEM,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Eliminar")).click();
        assertThat(pagina.locator("#dialogo-confirmar")).isVisible();
        pagina.locator("#dialogo-confirmar").getByText("Cancelar").click();
        assertThat(pagina.locator("#dialogo-confirmar")).isHidden();
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(2);

        opciones("Segunda consulta del historial").click();
        pagina.getByRole(com.microsoft.playwright.options.AriaRole.MENUITEM,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Eliminar")).click();
        assertThat(pagina.locator("#confirmar-titulo")).containsText("Segunda consulta del historial");
        pagina.locator("#confirmar-aceptar").click();
        pagina.waitForURL(base() + "/app");
        assertThat(pagina.locator("#aviso-historial")).hasText("Conversación eliminada.");
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(1);
        assertThat(pagina.locator("#barra-lateral")).not().containsText("Segunda consulta del historial");
    }

    @Test
    @DisplayName("El menú de tres puntos se maneja con el teclado y Escape devuelve el foco al botón")
    void menuConTeclado() {
        iniciarSesion(pagina, subNuevo());
        consultar("Consulta con teclado");
        Locator boton = opciones("Consulta con teclado");
        boton.focus();
        pagina.keyboard().press("Enter");
        assertThat(pagina.locator("#menu-conversacion")).isVisible();
        assertThat(pagina.getByRole(com.microsoft.playwright.options.AriaRole.MENUITEM,
                new com.microsoft.playwright.Page.GetByRoleOptions().setName("Renombrar"))).isFocused();
        pagina.keyboard().press("Escape");
        assertThat(pagina.locator("#menu-conversacion")).isHidden();
        assertThat(boton).isFocused();
    }

    @Test
    @DisplayName("Otra persona no ve ni puede gestionar las conversaciones ajenas aunque conozca su identificador")
    void aislamiento() {
        iniciarSesion(pagina, subNuevo());
        consultar("Consulta privada");
        String id = pagina.url().substring(pagina.url().lastIndexOf('/') + 1);

        var otraPersona = nuevoContexto();
        var paginaB = nuevaPagina(otraPersona);
        iniciarSesion(paginaB, subNuevo());
        var respuesta = paginaB.evaluate("""
                async (id) => {
                  const token = document.querySelector('meta[name="csrf-token"]').content;
                  const cabecera = document.querySelector('meta[name="csrf-header"]').content;
                  const r = await fetch('/api/conversaciones/' + id, { method: 'DELETE', headers: { [cabecera]: token } });
                  return r.status;
                }""", id);
        org.assertj.core.api.Assertions.assertThat(respuesta).isEqualTo(404);
        pagina.reload();
        assertThat(pagina.locator("#barra-lateral")).containsText("Consulta privada");
    }
}
