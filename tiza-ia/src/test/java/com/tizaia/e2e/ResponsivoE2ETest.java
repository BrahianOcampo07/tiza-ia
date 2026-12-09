package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ResponsivoE2ETest extends E2EBase {
    private static final int[] ANCHOS = {320, 375, 768, 1024, 1280, 1920};
    private static final String PALABRA_LARGA = "x".repeat(150);

    private static double desborde(Page p) {
        Number n = (Number) p.evaluate("() => Math.max(0, document.documentElement.scrollWidth - document.documentElement.clientWidth)");
        return n.doubleValue();
    }

    @SuppressWarnings("unchecked")
    private static List<String> objetivosPequenos(Page p, int minimo) {
        return (List<String>) p.evaluate("""
                (minimo) => [...document.querySelectorAll('a, button, input, textarea, select, summary')]
                  .filter(el => { const c = el.getBoundingClientRect(); const e = getComputedStyle(el);
                                  return c.width > 0 && c.height > 0 && e.visibility !== 'hidden' && !el.classList.contains('salto'); })
                  .filter(el => { const c = el.getBoundingClientRect(); return c.width < minimo || c.height < minimo; })
                  .map(el => el.tagName.toLowerCase() + '#' + (el.id || '') + ' "' + (el.innerText || el.getAttribute('aria-label') || '').trim().slice(0, 25)
                             + '" ' + Math.round(el.getBoundingClientRect().width) + 'x' + Math.round(el.getBoundingClientRect().height))
                """, minimo);
    }

    private String conversacionConTextoLargo() {
        doReturn("Respuesta con una palabra muy larga: " + PALABRA_LARGA + "\n\nhttps://ejemplo.invalid/" + PALABRA_LARGA)
                .when(clienteIa).consultar(anyList());
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Consulta con texto largo " + PALABRA_LARGA);
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        return pagina.url();
    }

    @Test
    @DisplayName("CP-22: ninguna pantalla desborda horizontalmente entre 320 y 1920 px, ni con palabras largas sin espacios")
    void sinDesbordeHorizontal() {
        String conversacion = conversacionConTextoLargo();
        List<String> direcciones = List.of(base() + "/", base() + "/planes", base() + "/app", conversacion, base() + "/app?ajustes=cuenta",
                base() + "/app/c/00000000-0000-4000-8000-0000000000ff");
        for (int ancho : ANCHOS) {
            pagina.setViewportSize(ancho, 800);
            for (String direccion : direcciones) {
                pagina.navigate(direccion);
                assertThat(desborde(pagina)).as("desborde horizontal en %s con %d px de ancho", direccion, ancho).isZero();
                if (pagina.locator("#zona-mensajes").count() > 0) {
                    Number interno = (Number) pagina.evaluate(
                            "() => { const z = document.getElementById('zona-mensajes'); return Math.max(0, z.scrollWidth - z.clientWidth); }");
                    assertThat(interno.doubleValue()).as("desborde interno de la zona de mensajes en %s con %d px", direccion, ancho).isZero();
                }
            }
        }
    }

    @Test
    @DisplayName("CP-22: con el texto ampliado al 200 % (reflujo) no aparece desplazamiento horizontal")
    void textoAmpliadoAl200() {
        String conversacion = conversacionConTextoLargo();
        pagina.setViewportSize(1280, 800);
        for (String direccion : List.of(base() + "/", base() + "/app", conversacion, base() + "/app?ajustes=cuenta")) {
            pagina.navigate(direccion);
            pagina.evaluate("() => { document.documentElement.style.fontSize = '200%'; }");
            assertThat(desborde(pagina)).as("desborde con texto al 200 %% en %s", direccion).isZero();
        }
    }

    @Test
    @DisplayName("CP-22: los objetivos táctiles miden al menos 24×24 px en móvil y escritorio (WCAG 2.2, 2.5.8)")
    void objetivosTactiles() {
        conversacionConTextoLargo();
        for (int ancho : new int[] {375, 1280}) {
            pagina.setViewportSize(ancho, 812);
            for (String ruta : List.of("/", "/app", "/app?ajustes=cuenta")) {
                pagina.navigate(base() + ruta);
                if (ancho == 375 && ruta.equals("/app")) {
                    pagina.locator("#boton-menu").click();
                }
                assertThat(objetivosPequenos(pagina, 24)).as("objetivos menores de 24 px en %s a %d px", ruta, ancho).isEmpty();
            }
        }
    }

    @Test
    @DisplayName("CP-22: un dispositivo móvil con pantalla táctil puede consultar tocando (emulación de teléfono)")
    void consultaConToquesEnTelefono() {
        BrowserContext telefono = nuevoContextoMovil();
        Page paginaMovil = nuevaPagina(telefono);
        iniciarSesion(paginaMovil, subNuevo());

        paginaMovil.locator("#texto").tap();
        paginaMovil.locator("#texto").fill("Consulta desde un teléfono");
        paginaMovil.locator("#boton-enviar").tap();
        paginaMovil.waitForURL(Pattern.compile(".*/app/c/.+"));
        com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(paginaMovil.locator("#lista-mensajes article")).containsText("Respuesta de prueba");

        paginaMovil.locator("#boton-menu").tap();
        paginaMovil.locator("#barra-lateral").waitFor();
        assertThat(desborde(paginaMovil)).isZero();
        assertThat(objetivosPequenos(paginaMovil, 24)).isEmpty();
    }

    private BrowserContext nuevoContextoMovil() {
        return nuevoContexto(new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true)
                .setDeviceScaleFactor(3).setLocale("es-CO"));
    }
}
