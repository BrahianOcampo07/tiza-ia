package com.tizaia;

import static com.tizaia.AyudaPruebas.crearConversacion;
import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.conversaciones.ServicioConversaciones;
import com.tizaia.ia.ClienteIASimulado;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class PaginasYApiTests {
    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("La página de inicio es pública y muestra el aviso orientativo")
    void inicioSeMuestra() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("no sustituye la asesoría de un abogado")));
    }

    @Test
    @DisplayName("RF-11: la pantalla de consulta tiene barra lateral con historial, campo central y botón de envío")
    void consultaTieneLaDistribucionEsperada() throws Exception {
        mvc.perform(get("/app").with(sesion(subNuevo()))).andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"barra-lateral\""),
                        containsString("id=\"texto\""),
                        containsString("id=\"boton-enviar\""),
                        containsString("name=\"csrf-token\""))));
    }

    @Test
    @DisplayName("RF-04: una conversación propia muestra sus mensajes en la página")
    void conversacionMuestraSusMensajes() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "¿Qué pasos debe seguir la institución antes de una sanción?");
        mvc.perform(get("/app/c/" + id).with(yo)).andExpect(status().isOk())
                .andExpect(content().string(containsString("debe seguir la institución")))
                .andExpect(content().string(containsString("Valida las normas citadas")));
    }

    @Test
    @DisplayName("Una conversación inexistente o con identificador inválido responde 404")
    void conversacionInexistenteDa404() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(get("/app/c/no-es-un-uuid").with(yo)).andExpect(status().isNotFound());
        mvc.perform(get("/app/c/00000000-0000-4000-8000-0000000000ff").with(yo)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("RF-02: enviar una consulta devuelve 201 con la respuesta del asistente")
    void enviarConsultaDevuelveRespuesta() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Primera consulta");
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("¿Qué documentos debo conservar?")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.respuesta.autor").value("ASISTENTE"));
    }

    @Test
    @DisplayName("CP-01: consulta vacía, en blanco o demasiado larga se rechaza con el formato de error único")
    void consultasInvalidasSeRechazan() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta inicial");
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("   ")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TEXTO_VACIO"));
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("x".repeat(ServicioConversaciones.LONGITUD_MAXIMA + 1))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TEXTO_MUY_LARGO"));
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("no es json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("SOLICITUD_INVALIDA"));
    }

    @Test
    @DisplayName("CP-04: si la IA falla responde 502 y la consulta del usuario se conserva")
    void falloDeIaConservaLaConsulta() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String texto = "Consulta que provocará un fallo " + ClienteIASimulado.ORDEN_ERROR;
        String cuerpo = mvc.perform(post("/api/conversaciones").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json(texto)))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.error.codigo").value("IA_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.error.idConversacion").exists())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String id = com.jayway.jsonpath.JsonPath.read(cuerpo, "$.error.idConversacion");
        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].titulo").value(startsWith("Consulta que provocará")));
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(jsonPath("$.mensajes.length()").value(1));
    }

    @Test
    @DisplayName("CP-04: si la IA tarda demasiado responde 504 y la consulta se conserva")
    void tiempoAgotadoDaGatewayTimeout() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta inicial");
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("Consulta lenta " + ClienteIASimulado.ORDEN_TIEMPO)))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error.codigo").value("IA_TIEMPO_AGOTADO"));
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mensajes[*].contenido")
                        .value(hasItem(containsString(ClienteIASimulado.ORDEN_TIEMPO))));
    }

    @Test
    @DisplayName("CP-17: el texto con HTML del usuario se muestra escapado, no interpretado")
    void textoConHtmlSeEscapa() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "<script>alert(1)</script>");
        mvc.perform(get("/app/c/" + id).with(yo)).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }

    @Test
    @DisplayName("RF-03/RF-04: una conversación nueva aparece primero en el historial del usuario")
    void conversacionNuevaApareceEnElHistorial() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        crearConversacion(mvc, yo, "Pregunta antigua sobre matrículas");
        crearConversacion(mvc, yo, "Pregunta nueva sobre uniformes escolares");
        mvc.perform(get("/api/conversaciones").with(yo))
                .andExpect(jsonPath("$[0].titulo").value("Pregunta nueva sobre uniformes escolares"))
                .andExpect(jsonPath("$[1].titulo").value("Pregunta antigua sobre matrículas"));
    }
}
