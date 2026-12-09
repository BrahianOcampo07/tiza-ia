package com.tizaia.conversaciones;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.ia.Cancelacion;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.ErrorIa;
import com.tizaia.ia.RespuestaIa;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@PruebaIntegracion
class RespuestaProgresivaTests {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private RepositorioUsuarios usuarios;

    @Autowired
    private RepositorioMensajes mensajes;

    @Autowired
    private ServicioConsumo consumo;

    @MockitoBean
    private ClienteIA clienteIa;

    @SuppressWarnings("unchecked")
    private void iaEntrega(String... fragmentos) {
        doAnswer(inv -> {
            Consumer<String> alFragmento = inv.getArgument(2);
            StringBuilder todo = new StringBuilder();
            for (String f : fragmentos) {
                alFragmento.accept(f);
                todo.append(f);
            }
            return new RespuestaIa(todo.toString(), 11L, 7L, "modelo-de-prueba");
        }).when(clienteIa).consultarEnFlujo(anyList(), any(), any());
    }

    private String flujo(MockHttpServletRequestBuilder peticion) throws Exception {
        MvcResult inicio = mvc.perform(peticion.accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
                .andExpect(request().asyncStarted()).andReturn();
        return mvc.perform(asyncDispatch(inicio)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MockHttpServletRequestBuilder crear(OidcLoginRequestPostProcessor yo, String texto) {
        return post("/api/conversaciones/flujo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json(texto));
    }

    private static String idDe(String sse) {
        String linea = sse.lines().filter(l -> l.startsWith("data:") && l.contains("idConversacion")).findFirst().orElseThrow();
        return JsonPath.read(linea.substring(5), "$.idConversacion");
    }

    @Test
    @DisplayName("El flujo emite inicio, fragmentos y fin; la respuesta completa queda guardada")
    void emiteYGuarda() throws Exception {
        iaEntrega("Primero ", "revisa el manual.");
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());

        String sse = flujo(crear(yo, "¿Qué reviso?"));

        assertThat(sse).contains("event: inicio", "event: fragmento", "event: fin");
        assertThat(sse.indexOf("event: inicio")).isLessThan(sse.indexOf("event: fragmento"));
        assertThat(sse.indexOf("event: fragmento")).isLessThan(sse.indexOf("event: fin"));
        assertThat(sse).contains("\"t\":\"Primero \"").contains("\"interrumpida\":false");
        String id = idDe(sse);
        mvc.perform(get("/api/conversaciones/" + id).with(yo))
                .andExpect(jsonPath("$.mensajes[1].contenido").value("Primero revisa el manual."))
                .andExpect(jsonPath("$.mensajes[1].interrumpida").value(false));
    }

    @Test
    @DisplayName("Si la persona detiene la generación, lo recibido se guarda como respuesta interrumpida")
    void laInterrupcionGuardaLoParcial() throws Exception {
        when(clienteIa.consultarEnFlujo(anyList(), any(), any())).thenAnswer(inv -> {
            Consumer<String> alFragmento = inv.getArgument(2);
            alFragmento.accept("Respuesta a medias");
            throw new Cancelacion();
        });
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());

        String sse = flujo(crear(yo, "Consulta larga"));

        assertThat(sse).contains("\"interrumpida\":true").contains("\"motivo\":\"usuario\"");
        mvc.perform(get("/api/conversaciones/" + idDe(sse)).with(yo))
                .andExpect(jsonPath("$.mensajes[1].contenido").value("Respuesta a medias"))
                .andExpect(jsonPath("$.mensajes[1].interrumpida").value(true));
    }

    @Test
    @DisplayName("Si la IA falla antes de responder: evento de error, consulta conservada y reintento sin duplicar el mensaje")
    void falloYReintento() throws Exception {
        when(clienteIa.consultarEnFlujo(anyList(), any(), any())).thenThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada"));
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);

        String sse = flujo(crear(yo, "Consulta que falla"));

        assertThat(sse).contains("event: error", "IA_NO_DISPONIBLE").doesNotContain("event: fin");
        String id = idDe(sse);
        UUID usuarioId = usuarios.findBySub(sub).orElseThrow().id();
        assertThat(mensajes.findByConversacionIdOrderByOrden(UUID.fromString(id))).hasSize(1);
        long consumidas = consumo.consultasDesde(usuarioId, Instant.EPOCH);

        iaEntrega("Ahora sí responde.");
        String reintento = flujo(post("/api/conversaciones/" + id + "/responder/flujo").with(yo).with(csrf()));

        assertThat(reintento).contains("event: fin");
        mvc.perform(get("/api/conversaciones/" + id).with(yo))
                .andExpect(jsonPath("$.mensajes.length()").value(2))
                .andExpect(jsonPath("$.mensajes[0].autor").value("USUARIO"))
                .andExpect(jsonPath("$.mensajes[1].contenido").value("Ahora sí responde."));
        assertThat(consumo.consultasDesde(usuarioId, Instant.EPOCH)).as("el reintento no cuenta otra consulta").isEqualTo(consumidas);
    }

    @Test
    @DisplayName("No se puede pedir respuesta si la última consulta ya la tiene (409), ni en conversaciones ajenas (404)")
    void reintentoSoloSiHaceFalta() throws Exception {
        iaEntrega("Respuesta.");
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        String id = idDe(flujo(crear(a, "Consulta")));

        mvc.perform(post("/api/conversaciones/" + id + "/responder/flujo").with(a).with(csrf()).accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("NADA_QUE_RESPONDER"));
        mvc.perform(post("/api/conversaciones/" + id + "/responder/flujo").with(b).with(csrf()).accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes/flujo").with(b).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("intruso")).accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Las validaciones salen como JSON antes de empezar el flujo (texto vacío 400, sin sesión 401)")
    void erroresAntesDelFlujo() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(crear(yo, "   ").accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TEXTO_VACIO"));
        mvc.perform(post("/api/conversaciones/flujo").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("hola")))
                .andExpect(status().isUnauthorized());
    }
}
