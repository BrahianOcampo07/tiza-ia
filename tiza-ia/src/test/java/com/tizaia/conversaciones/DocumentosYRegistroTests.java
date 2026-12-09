package com.tizaia.conversaciones;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.Instrucciones;
import com.tizaia.ia.RespuestaIa;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@PruebaIntegracion
@TestPropertySource(properties = "tiza.registro.exigir-institucion=true")
class DocumentosYRegistroTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private RepositorioUsuarios usuarios;
    @Autowired
    private ServicioSuscripciones suscripciones;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private ClienteIA clienteIa;

    private final List<String> instrucciones = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepararIa() {
        instrucciones.clear();
        doAnswer(inv -> {
            instrucciones.add(inv.getArgument(1));
            Consumer<String> alFragmento = inv.getArgument(2);
            alFragmento.accept("CONSIDERANDO que…");
            return new RespuestaIa("CONSIDERANDO que…", 20L, 10L, "modelo-de-prueba");
        }).when(clienteIa).consultarEnFlujo(anyList(), any(), any());
    }

    private String flujo(MockHttpServletRequestBuilder peticion) throws Exception {
        MvcResult inicio = mvc.perform(peticion.accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
                .andExpect(request().asyncStarted()).andReturn();
        return mvc.perform(asyncDispatch(inicio)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private String conversacionDe(OidcLoginRequestPostProcessor yo) throws Exception {
        String sse = flujo(post("/api/conversaciones/flujo").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json("Un estudiante incumplió el manual")));
        String linea = sse.lines().filter(l -> l.startsWith("data:") && l.contains("idConversacion")).findFirst().orElseThrow();
        return JsonPath.read(linea.substring(5), "$.idConversacion");
    }

    private static MockHttpServletRequestBuilder documento(OidcLoginRequestPostProcessor yo, String id, String cuerpo) {
        return post("/api/conversaciones/" + id + "/documentos/flujo").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private void asignarPlan(String sub, String plan) {
        Long planId = jdbc.queryForObject("select id from plan where nombre = ?", Long.class, plan);
        suscripciones.asignar(usuarios.findBySub(sub).orElseThrow().id(), planId);
    }

    private int mensajes(String conversacion) {
        return jdbc.queryForObject("select count(*) from mensaje where conversacion_id = cast(? as uuid)", Integer.class, conversacion);
    }

    @Test
    @DisplayName("RF-06: sin institución se pide completar el registro; al guardarla se entra a la aplicación")
    void registroConInstitucion() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(get("/app").with(yo)).andExpect(redirectedUrl("/app/registro"));
        mvc.perform(get("/app/registro").with(yo)).andExpect(status().isOk());

        mvc.perform(put("/api/yo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Rectora Prueba\",\"institucion\":\"Institución Educativa Central\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/app").with(yo)).andExpect(status().isOk());
        mvc.perform(get("/app/registro").with(yo)).andExpect(redirectedUrl("/app"));
    }

    @Test
    @DisplayName("RF-08: sin el plan Avanzado no se generan documentos y no queda ni se cobra nada")
    void requiereElPlanAvanzado() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        String id = conversacionDe(yo);
        for (String plan : new String[] {"Gratuito", "Básico"}) {
            asignarPlan(sub, plan);
            mvc.perform(documento(yo, id, "{\"tipo\":\"RESOLUCION\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("FUNCION_NO_INCLUIDA"));
        }
        assertThat(mensajes(id)).isEqualTo(2);
    }

    @Test
    @DisplayName("RF-05: con el plan Avanzado se redacta el borrador con la instrucción propia y queda marcado en el historial")
    void generaElBorrador() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        String id = conversacionDe(yo);
        asignarPlan(sub, "Avanzado");

        String sse = flujo(documento(yo, id, "{\"tipo\":\"RESOLUCION\",\"indicaciones\":\"Incluir recursos\"}"));

        assertThat(sse).contains("event: fin", "\"documento\":\"RESOLUCION\"");
        assertThat(instrucciones.get(instrucciones.size() - 1))
                .contains(Instrucciones.MARCA_DOCUMENTO, "Resolución rectoral", "No escribas nombres");
        mvc.perform(get("/api/conversaciones/" + id).with(yo))
                .andExpect(jsonPath("$.mensajes[2].contenido").value(org.hamcrest.Matchers.containsString("Indicaciones: Incluir recursos")))
                .andExpect(jsonPath("$.mensajes[3].documento").value("RESOLUCION"))
                .andExpect(jsonPath("$.mensajes[1].documento").doesNotExist());
    }

    @Test
    @DisplayName("La ocupación de la ventana de contexto viaja al terminar la respuesta y en el detalle de la conversación")
    void informaElContexto() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = conversacionDe(yo);
        mvc.perform(get("/api/conversaciones/" + id).with(yo))
                .andExpect(jsonPath("$.contexto.porcentaje").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.contexto.resumida").value(false))
                .andExpect(jsonPath("$.contexto.mensajesCompletos").value(2))
                .andExpect(jsonPath("$.contexto.mensajesResumidos").value(0))
                .andExpect(jsonPath("$.contexto.tokensTotales").value(12000))
                .andExpect(jsonPath("$.contexto.umbralResumen").value(75));
        assertThat(flujo(post("/api/conversaciones/" + id + "/mensajes/flujo").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json("¿Y los recursos?")))).contains("\"contexto\":{\"porcentaje\":");
    }

    @Test
    @DisplayName("Se rechazan un tipo desconocido y una conversación ajena")
    void validaTipoYPropietario() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        String id = conversacionDe(yo);
        asignarPlan(sub, "Avanzado");
        mvc.perform(documento(yo, id, "{\"tipo\":\"CONTRATO\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TIPO_DOCUMENTO_INVALIDO"));

        String subAjeno = subNuevo();
        OidcLoginRequestPostProcessor otro = sesion(subAjeno);
        conversacionDe(otro);
        asignarPlan(subAjeno, "Avanzado");
        mvc.perform(documento(otro, id, "{\"tipo\":\"ACTA\"}")).andExpect(status().isNotFound());
        assertThat(mensajes(id)).isEqualTo(2);
    }
}
