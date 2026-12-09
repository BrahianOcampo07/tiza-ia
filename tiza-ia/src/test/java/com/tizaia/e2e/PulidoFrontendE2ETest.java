package com.tizaia.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PulidoFrontendE2ETest extends E2EBase {
    private static final List<String> ETIQUETAS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa");

    private void sinViolaciones(Page p, String pantalla) {
        assertThat(new AxeBuilder(p).withTags(ETIQUETAS).analyze().getViolations())
                .as("violaciones de accesibilidad en «%s»", pantalla).isEmpty();
    }

    @Test
    @DisplayName("RF-10: la marca usa el isotipo y el favicon propios y no muestra la etiqueta «Prototipo»")
    void marcaPropia() {
        pagina.navigate(base() + "/");
        assertThat(pagina.locator("link[rel=icon]").getAttribute("href")).endsWith("/img/favicon.svg");
        assertThat(pagina.locator("body").innerText()).doesNotContain("Prototipo");
        assertThat(pagina.locator("img[src$='isotipo-marfil.svg'], img[src$='isotipo-bosque.svg']").count()).isGreaterThan(0);
        iniciarSesion(pagina, subNuevo());
        assertThat(pagina.locator("body").innerText()).doesNotContain("Prototipo");
    }

    @Test
    @DisplayName("RF-01: una consulta de ejemplo rellena el campo sin enviarla")
    void ejemplosRellenanElCampo() {
        iniciarSesion(pagina, subNuevo());
        var ejemplos = pagina.locator("[data-ejemplo]");
        assertThat(ejemplos.count()).isEqualTo(4);
        String texto = ejemplos.first().getAttribute("data-texto-ejemplo");
        ejemplos.first().click();
        assertThat(pagina.locator("#texto").inputValue()).isEqualTo(texto);
        assertThat(pagina.url()).doesNotContain("/app/c/");
    }

    @Test
    @DisplayName("RF-04: cada mensaje muestra su hora y el historial se agrupa por fecha")
    void horaYAgrupacion() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#texto").fill("Consulta para ver la hora");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
        pagina.locator("#lista-mensajes article").first().waitFor();
        assertThat(pagina.locator("#lista-mensajes time[data-hora]").first().innerText()).matches("(?s).*[0-9]{1,2}:[0-9]{2}.*");
        pagina.reload();
        assertThat(pagina.locator("#lista-mensajes time[data-hora]").first().innerText()).matches("(?s).*[0-9]{1,2}:[0-9]{2}.*");
        assertThat(pagina.locator("#barra-lateral h3").first().textContent()).isEqualTo("Hoy");
    }

    @Test
    @DisplayName("RF-02: «Copiar» deja la respuesta en el portapapeles y lo anuncia")
    void copiarRespuesta() {
        var contexto = nuevoContexto();
        contexto.grantPermissions(List.of("clipboard-read", "clipboard-write"));
        Page p = nuevaPagina(contexto);
        iniciarSesion(p, subNuevo());
        p.locator("#texto").fill("Consulta para copiar");
        p.locator("#boton-enviar").click();
        p.locator("#lista-mensajes article").first().waitFor();
        p.locator("[data-copiar]").first().click();
        String copiado = (String) p.evaluate("navigator.clipboard.readText()");
        assertThat(copiado).isEqualTo("Respuesta de prueba");
        assertThat(p.locator("#lista-mensajes [data-copiar]").first().innerText()).containsIgnoringCase("copiad");
    }

    @Test
    @DisplayName("RF-12: la página de planes es pública, informativa, accesible y sin formularios de pago")
    void planes() {
        pagina.navigate(base() + "/planes");
        assertThat(pagina.locator("h1").innerText()).isEqualTo("Planes");
        assertThat(pagina.locator("main").innerText()).contains("$20.000", "$100.000");
        assertThat(pagina.locator("main form, main input").count()).isZero();
        sinViolaciones(pagina, "planes");
        pagina.setViewportSize(320, 700);
        assertThat((Boolean) pagina.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).as("sin desborde horizontal a 320 px").isTrue();
    }

    @Test
    @DisplayName("RF-08: el entorno administrativo es solo para ADMIN (layout propio con tres secciones) y sus páginas son accesibles")
    void administracion() {
        iniciarSesion(pagina, subNuevo());
        pagina.locator("#boton-cuenta").click();
        assertThat(pagina.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("Administración")).count()).isZero();
        var respuesta = pagina.navigate(base() + "/admin");
        assertThat(respuesta.status()).isEqualTo(403);
        assertThat(pagina.locator("h1").innerText()).contains("No tienes permiso");
        sinViolaciones(pagina, "403");

        String subAdmin = subNuevo();
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora de Prueba", "admin-pulido@ejemplo.invalid", Rol.ADMIN));
        Page admin = nuevaPagina(nuevoContexto());
        admin.navigate(direccionDeSesion(subAdmin, "/app"));
        admin.waitForURL(base() + "/admin");
        assertThat(admin.locator("h1").innerText()).isEqualTo("Panel general");
        var secciones = admin.locator("nav[aria-label=Administración] a");
        assertThat(secciones.allInnerTexts()).containsExactly("Panel general", "Usuarios", "Suscripciones", "Auditoría", "Tokens");
        sinViolaciones(admin, "panel general");

        admin.navigate(base() + "/admin/usuarios?q=admin-pulido");
        assertThat(admin.locator("table").innerText()).contains("admin-pulido@ejemplo.invalid", "Administrador");
        assertThat(admin.locator("body").innerText()).doesNotContain("Respuesta de prueba");
        sinViolaciones(admin, "usuarios");

        admin.navigate(base() + "/admin/suscripciones");
        sinViolaciones(admin, "suscripciones");
        admin.navigate(base() + "/admin/suscripciones?pestana=planes");
        assertThat(admin.locator("#lista-planes").innerText()).contains("Gratuito", "Básico", "Avanzado");
        sinViolaciones(admin, "planes (administración)");
        admin.navigate(base() + "/admin/tokens");
        admin.locator("#kpi-costo-mes:not(:has-text('—'))").waitFor();
        sinViolaciones(admin, "tokens (administración)");
    }

    @Test
    @DisplayName("RF-11: en móvil la consulta vacía con ejemplos no desborda y es accesible")
    void consultaVaciaEnMovil() {
        pagina.setViewportSize(320, 700);
        iniciarSesion(pagina, subNuevo());
        assertThat((Boolean) pagina.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).isTrue();
        sinViolaciones(pagina, "consulta vacía en móvil");
    }

    @Test
    @DisplayName("Chat: el campo crece con el texto, la barra se pliega recordando el estado y el historial se filtra")
    void barraYCompositorDinamicos() {
        iniciarSesion(pagina, subNuevo());
        for (String consulta : new String[] {"Consulta sobre convivencia escolar", "Contrato de docente por horas"}) {
            pagina.locator("#texto").fill(consulta);
            pagina.locator("#boton-enviar").click();
            pagina.waitForURL(Pattern.compile(".*/app/c/.+"));
            pagina.locator("#barra-lateral").getByText("Nueva consulta").click();
        }
        double alturaInicial = ((Number) pagina.locator("#texto").evaluate("e => e.getBoundingClientRect().height")).doubleValue();
        pagina.locator("#texto").fill("uno\ndos\ntres\ncuatro");
        double alturaConTexto = ((Number) pagina.locator("#texto").evaluate("e => e.getBoundingClientRect().height")).doubleValue();
        assertThat(alturaConTexto).isGreaterThan(alturaInicial);

        pagina.locator("#buscar-consultas").fill("CONVIVENCIA");
        assertThat(pagina.locator("#barra-lateral [data-consulta]:not([hidden])").count()).isEqualTo(1);
        pagina.locator("#buscar-consultas").fill("zzz");
        assertThat(pagina.locator("#barra-lateral [data-consulta]:not([hidden])").count()).isZero();
        assertThat(pagina.locator("#sin-resultados").isVisible()).isTrue();
        pagina.locator("#buscar-consultas").press("Escape");
        assertThat(pagina.locator("#barra-lateral [data-consulta]:not([hidden])").count()).isEqualTo(2);

        pagina.locator("#boton-plegar").click();
        pagina.waitForTimeout(400);
        assertThat(((Number) pagina.locator("#barra-lateral").evaluate("e => e.getBoundingClientRect().width")).doubleValue()).isLessThan(100.0);
        pagina.reload();
        assertThat(pagina.locator("#boton-plegar").getAttribute("aria-expanded")).isEqualTo("false");
        pagina.locator("#boton-plegar").click();
        pagina.waitForTimeout(400);
        assertThat(((Number) pagina.locator("#barra-lateral").evaluate("e => e.getBoundingClientRect().width")).doubleValue()).isGreaterThan(200.0);
        sinViolaciones(pagina, "consulta con barra y compositor nuevos");
    }

    @Test
    @DisplayName("Las páginas legales se enlazan desde el pie de la portada y son accesibles")
    void paginasLegales() {
        pagina.navigate(base() + "/");
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Términos de uso")).click();
        pagina.waitForURL(Pattern.compile(".*/terminos"));
        assertThat(pagina.locator("h1").innerText()).isEqualTo("Términos de uso");
        sinViolaciones(pagina, "términos de uso");

        pagina.navigate(base() + "/");
        pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Política de privacidad")).click();
        pagina.waitForURL(Pattern.compile(".*/privacidad"));
        assertThat(pagina.locator("h1").innerText()).contains("Política de privacidad");
        sinViolaciones(pagina, "política de privacidad");
    }
}
