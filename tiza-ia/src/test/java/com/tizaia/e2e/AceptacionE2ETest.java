package com.tizaia.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.ErrorIa;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AceptacionE2ETest extends E2EBase {
    private static final Pattern URL_DE_CONVERSACION = Pattern.compile(".*/app/c/[0-9a-f-]{36}");

    private void completarPerfil(Page p, String nombre, String institucion) {
        p.navigate(base() + "/app/perfil");
        p.locator("#nombre").fill(nombre);
        p.locator("#institucion").fill(institucion);
        p.locator("#boton-guardar").click();
        assertThat(p.locator("#estado-perfil")).hasText("Cambios guardados.");
    }

    @Test
    @DisplayName("Aceptación: la rectora completa su perfil, consulta, continúa el caso, abre otro tema y revisa su historial")
    void escenarioDeLaRectora() {
        iniciarSesion(pagina, subNuevo());
        completarPerfil(pagina, "Marta Rectora", "Colegio Mayor de Prueba");
        pagina.navigate(base() + "/app");
        assertThat(pagina.locator("#barra-lateral")).containsText("Marta Rectora");

        pagina.locator("#texto").fill("¿Qué pasos debo seguir antes de aplicar una sanción disciplinaria?");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        String primerCaso = pagina.url();
        assertThat(pagina.locator("#lista-mensajes article")).containsText("Respuesta de prueba");
        assertThat(pagina.locator("#lista-mensajes article")).containsText("Valida las normas citadas");
        pagina.locator("#texto").fill("¿Debo notificar a los acudientes por escrito?");
        pagina.locator("#texto").press("Enter");
        assertThat(pagina.locator("#lista-mensajes article")).hasCount(2);

        pagina.locator("#barra-lateral").getByText("Nueva consulta").click();
        pagina.waitForURL(base() + "/app");
        pagina.locator("#texto").fill("¿Cómo debo informar a las familias sobre el uso de sus datos en la matrícula?");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(2);

        pagina.locator("#barra-lateral ul a", new Page.LocatorOptions().setHasText("Qué pasos debo seguir")).click();
        pagina.waitForURL(primerCaso);
        assertThat(pagina.locator("#lista-mensajes article")).hasCount(2);
        assertThat(pagina.locator("#lista-mensajes")).containsText("¿Debo notificar a los acudientes por escrito?");
    }

    @Test
    @DisplayName("Aceptación: el directivo docente supera una falla del asistente sin perder su consulta y ve siempre el aviso orientativo")
    void escenarioDelDirectivo() {
        iniciarSesion(pagina, subNuevo());
        completarPerfil(pagina, "Carlos Coordinador", "Institución Técnica de Prueba");
        pagina.navigate(base() + "/app");
        assertThat(pagina.locator("#aviso-privacidad")).containsText("Tiza.ia puede equivocarse");

        doThrow(new ErrorIa(ErrorIa.Tipo.TIEMPO_AGOTADO, "tiempo agotado simulado"))
                .doReturn("Respuesta tras reintentar").when(clienteIa).consultar(anyList());
        pagina.locator("#texto").fill("¿Qué debo tener en cuenta al contratar un docente por horas?");
        pagina.locator("#boton-enviar").click();
        assertThat(pagina.locator("[role=alert]")).containsText("tardó demasiado");
        assertThat(pagina.locator("[role=alert]")).containsText("Tu consulta se conservó");

        pagina.getByText("Reintentar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        assertThat(pagina.locator("#lista-mensajes article")).containsText("Respuesta tras reintentar");
        assertThat(pagina.locator("#aviso-privacidad")).containsText("Tiza.ia puede equivocarse");
        pagina.navigate(base() + "/app");
        assertThat(pagina.locator("#barra-lateral ul a")).hasCount(1);
    }

    @Test
    @DisplayName("Aceptación: la administradora ve a las personas registradas pero nunca el contenido de sus conversaciones")
    void escenarioDeLaAdministradora() {
        doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());

        iniciarSesion(pagina, subNuevo());
        completarPerfil(pagina, "Elena Docente Directiva", "Escuela Rural de Prueba");
        pagina.navigate(base() + "/app");
        pagina.locator("#texto").fill("Consulta confidencial sobre un caso de convivencia escolar");
        pagina.locator("#boton-enviar").click();
        pagina.waitForURL(URL_DE_CONVERSACION);
        String conversacionAjena = pagina.url();

        String subAdmin = subNuevo();
        repositorioUsuarios.save(new Usuario(subAdmin, "Administradora de Prueba", "admin-aceptacion@ejemplo.invalid", Rol.ADMIN));
        BrowserContext otroNavegador = nuevoContexto();
        Page paginaAdmin = nuevaPagina(otroNavegador);
        paginaAdmin.navigate(direccionDeSesion(subAdmin, "/admin"));
        paginaAdmin.waitForURL(base() + "/admin");

        Response lista = paginaAdmin.navigate(base() + "/api/admin/usuarios");
        org.assertj.core.api.Assertions.assertThat(lista.status()).isEqualTo(200);
        String cuerpo = paginaAdmin.locator("body").innerText();
        org.assertj.core.api.Assertions.assertThat(cuerpo).contains("Elena Docente Directiva", "Escuela Rural de Prueba")
                .doesNotContain("confidencial", "convivencia escolar", "Respuesta de prueba");

        paginaAdmin.navigate(conversacionAjena);
        paginaAdmin.waitForURL(base() + "/admin");
        org.assertj.core.api.Assertions.assertThat(paginaAdmin.locator("body").innerText())
                .as("la administradora no ve conversaciones ajenas").doesNotContain("confidencial", "convivencia escolar");

        Response denegada = pagina.navigate(base() + "/api/admin/usuarios");
        org.assertj.core.api.Assertions.assertThat(denegada.status()).isEqualTo(403);
    }
}
