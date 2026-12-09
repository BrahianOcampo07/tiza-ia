package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.options.BoundingBox;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InterfazE2ETest extends E2EBase {
    @Test
    @DisplayName("CP-20: en escritorio, el historial queda a la izquierda, la consulta al centro y el botón junto al campo")
    void distribucionEnEscritorio() {
        iniciarSesion(pagina, subNuevo());

        BoundingBox panel = pagina.locator("#barra-lateral").boundingBox();
        BoundingBox principal = pagina.locator("#contenido").boundingBox();
        BoundingBox campo = pagina.locator("#texto").boundingBox();
        BoundingBox boton = pagina.locator("#boton-enviar").boundingBox();

        assertThat(panel.x + panel.width).as("el historial termina donde empieza la zona principal").isLessThanOrEqualTo(principal.x + 1);
        assertThat(campo.x).as("el campo está en la zona principal").isGreaterThanOrEqualTo(principal.x);
        assertThat(boton.x).as("el botón de envío está a la derecha del campo").isGreaterThan(campo.x + campo.width / 2);
        BoundingBox saludo = pagina.locator("h1").boundingBox();
        assertThat(campo.y).as("el campo de consulta queda bajo el saludo").isGreaterThan(saludo.y + saludo.height);
        assertThat(boton.y).as("botón y campo en la misma franja").isBetween(campo.y, campo.y + campo.height + 120);
    }

    @Test
    @DisplayName("CP-22: en pantalla pequeña el historial es un menú que se abre, se cierra con Escape y devuelve el foco")
    void menuDelHistorialEnMovil() {
        pagina.setViewportSize(375, 812);
        iniciarSesion(pagina, subNuevo());

        assertThat(pagina.locator("#barra-lateral")).isHidden();
        assertThat(pagina.locator("#boton-menu")).isVisible();
        assertThat(pagina.locator("#boton-menu")).hasAttribute("aria-expanded", "false");

        pagina.locator("#boton-menu").click();
        assertThat(pagina.locator("#barra-lateral")).isVisible();
        assertThat(pagina.locator("#boton-menu")).hasAttribute("aria-expanded", "true");

        pagina.keyboard().press("Escape");
        assertThat(pagina.locator("#barra-lateral")).isHidden();
        assertThat(pagina.locator("#boton-menu")).isFocused();

        pagina.locator("#boton-menu").click();
        assertThat(pagina.locator("#barra-lateral")).isVisible();
        pagina.mouse().click(340, 300);
        assertThat(pagina.locator("#barra-lateral")).isHidden();

        assertThat(pagina.locator("#texto")).isVisible();
        assertThat(pagina.locator("#boton-enviar")).isVisible();
        BoundingBox boton = pagina.locator("#boton-enviar").boundingBox();
        assertThat(boton.x + boton.width).as("el botón cabe en 375 px").isLessThanOrEqualTo(375);
    }
}
