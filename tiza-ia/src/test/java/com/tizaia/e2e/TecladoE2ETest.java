package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CP-21: uso completo solo con teclado (orden de foco, enlace de salto, foco visible, envío, menú). */
class TecladoE2ETest extends E2EBase {
    @SuppressWarnings("unchecked")
    private Map<String, Object> enFoco(Page p) {
        return (Map<String, Object>) p.evaluate("""
                () => {
                  const el = document.activeElement;
                  const estilo = getComputedStyle(el);
                  const caja = el.getBoundingClientRect();
                  return {
                    etiqueta: el.tagName.toLowerCase(),
                    id: el.id || '',
                    texto: (el.innerText || el.getAttribute('aria-label') || '').trim().slice(0, 40),
                    contorno: estilo.outlineStyle !== 'none' && parseFloat(estilo.outlineWidth) >= 2,
                    ancho: caja.width,
                    alto: caja.height
                  };
                }""");
    }

    @Test
    @DisplayName("CP-21: el enlace «Saltar al contenido» aparece con el primer Tab y lleva el foco a la zona principal")
    void enlaceDeSalto() {
        iniciarSesion(pagina, subNuevo());
        pagina.keyboard().press("Tab");
        Map<String, Object> primero = enFoco(pagina);
        assertThat(primero.get("texto")).isEqualTo("Saltar al contenido");
        assertThat((Double) primero.get("ancho")).as("el enlace de salto es visible al recibir el foco").isGreaterThan(40);
        assertThat(primero.get("contorno")).isEqualTo(true);

        pagina.keyboard().press("Enter");
        boolean llegoAlCampo = false;
        for (int i = 0; i < 4 && !llegoAlCampo; i++) {
            pagina.keyboard().press("Tab");
            llegoAlCampo = "texto".equals(enFoco(pagina).get("id"));
        }
        assertThat(llegoAlCampo).as("tras el salto, en pocos Tab se llega al campo de consulta").isTrue();
    }

    @Test
    @DisplayName("CP-21: el orden de tabulación es lógico y todo elemento enfocable muestra un contorno de foco")
    void ordenDeTabulacionYFocoVisible() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Consulta de prueba");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        pagina.navigate(base() + "/app");

        List<String> recorrido = new ArrayList<>();
        List<String> sinContorno = new ArrayList<>();
        for (int i = 0; i < 18 && recorrido.size() < 15; i++) {
            pagina.keyboard().press("Tab");
            Map<String, Object> foco = enFoco(pagina);
            if ("body".equals(foco.get("etiqueta"))) {
                continue;
            }
            String nombre = foco.get("etiqueta") + ":" + (foco.get("id").toString().isEmpty() ? foco.get("texto") : foco.get("id"));
            recorrido.add(nombre);
            if (!Boolean.TRUE.equals(foco.get("contorno"))) {
                sinContorno.add(nombre);
            }
        }
        assertThat(sinContorno).as("elementos enfocables sin contorno de foco visible (recorrido: %s)", recorrido).isEmpty();
        assertThat(recorrido).startsWith("a:Saltar al contenido");
        int nueva = recorrido.indexOf(recorrido.stream().filter(e -> e.startsWith("a:Nueva consulta")).findFirst().orElse("-"));
        assertThat(nueva).isPositive();
        assertThat(nueva).isLessThan(recorrido.indexOf("button:boton-cuenta"));
        assertThat(recorrido.indexOf("button:boton-cuenta")).isLessThan(recorrido.indexOf("textarea:texto"));
        assertThat(recorrido.indexOf("textarea:texto")).isLessThan(recorrido.indexOf("button:boton-enviar"));
    }

    @Test
    @DisplayName("CP-21: se puede consultar solo con teclado; Mayús+Enter inserta un salto de línea y el foco vuelve al campo")
    void consultarConTeclado() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").focus();
        pagina.keyboard().type("Primera línea");
        pagina.keyboard().press("Shift+Enter");
        pagina.keyboard().type("Segunda línea");
        assertThat((String) pagina.locator("#texto").inputValue()).isEqualTo("Primera línea\nSegunda línea");

        pagina.keyboard().press("Enter");
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        pagina.locator("#texto").focus();
        pagina.keyboard().type("Otra consulta");
        pagina.keyboard().press("Enter");
        pagina.locator("#lista-mensajes article").nth(1).waitFor();
        assertThat(enFoco(pagina).get("id")).as("tras recibir la respuesta, el foco está en el campo").isEqualTo("texto");
    }

    @Test
    @DisplayName("CP-21: el botón del menú en móvil se opera con Enter y Escape devuelve el foco")
    void menuConTeclado() {
        pagina.setViewportSize(375, 812);
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#boton-menu").focus();
        pagina.keyboard().press("Enter");
        assertThat(pagina.locator("#boton-menu").getAttribute("aria-expanded")).isEqualTo("true");
        pagina.locator("#barra-lateral").waitFor();

        pagina.keyboard().press("Escape");
        assertThat(pagina.locator("#boton-menu").getAttribute("aria-expanded")).isEqualTo("false");
        assertThat(enFoco(pagina).get("id")).isEqualTo("boton-menu");
    }
}
