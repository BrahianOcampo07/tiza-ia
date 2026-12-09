package com.tizaia.conversaciones;

import static com.tizaia.AyudaPruebas.crearConversacion;
import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.ErrorIa;
import com.tizaia.ia.Turno;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class AislamientoYContextoTests {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private RepositorioUsuarios usuarios;

    @MockitoBean(answers = org.mockito.Answers.CALLS_REAL_METHODS)
    private ClienteIA clienteIa;

    @BeforeEach
    void iaResponde() {
        when(clienteIa.consultar(anyList())).thenReturn("Respuesta de prueba");
    }

    @SuppressWarnings("unchecked")
    private List<Turno> ultimaConsulta() {
        ArgumentCaptor<List<Turno>> captor = ArgumentCaptor.forClass(List.class);
        verify(clienteIa, atLeastOnce()).consultar(captor.capture());
        List<List<Turno>> todas = captor.getAllValues();
        return todas.get(todas.size() - 1);
    }

    private void enviar(OidcLoginRequestPostProcessor yo, String id, String texto) throws Exception {
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json(texto))).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("CP-05: una conversación conserva su contexto: la segunda consulta lleva los mensajes anteriores")
    void laConversacionConservaElContexto() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Primera pregunta");
        enviar(yo, id, "Segunda pregunta");

        assertThat(ultimaConsulta()).containsExactly(
                Turno.usuario("Primera pregunta"), Turno.asistente("Respuesta de prueba"), Turno.usuario("Segunda pregunta"));
    }

    @Test
    @DisplayName("CP-06: dos conversaciones del mismo usuario no mezclan su contexto")
    void conversacionesDistintasNoMezclanContexto() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String primera = crearConversacion(mvc, yo, "Tema de matrículas");
        String segunda = crearConversacion(mvc, yo, "Tema de contratación");
        enviar(yo, segunda, "Más sobre contratación");

        assertThat(ultimaConsulta()).extracting(Turno::texto)
                .contains("Tema de contratación", "Más sobre contratación")
                .doesNotContain("Tema de matrículas");
        enviar(yo, primera, "Más sobre matrículas");
        assertThat(ultimaConsulta()).extracting(Turno::texto)
                .contains("Tema de matrículas").doesNotContain("Tema de contratación");
    }

    @Test
    @DisplayName("CP-06: el contexto enviado a la IA nunca incluye mensajes de otro usuario")
    void elContextoNoIncluyeMensajesDeOtroUsuario() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        crearConversacion(mvc, a, "Secreto de la usuaria A");
        String deB = crearConversacion(mvc, b, "Pregunta de la usuaria B");
        enviar(b, deB, "Otra de B");

        assertThat(ultimaConsulta()).extracting(Turno::texto).noneMatch(t -> t.contains("Secreto de la usuaria A"));
    }

    @Test
    @DisplayName("RF-03: mientras cabe en el presupuesto, el contexto conserva todo el historial y empieza por el usuario")
    void elContextoConservaElHistorialMientrasCabe() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Mensaje 1");
        for (int i = 2; i <= 9; i++) {
            enviar(yo, id, "Mensaje " + i);
        }
        List<Turno> turnos = ultimaConsulta();
        assertThat(turnos).hasSize(17);
        assertThat(turnos.get(0)).isEqualTo(Turno.usuario("Mensaje 1"));
        assertThat(turnos.get(turnos.size() - 1)).isEqualTo(Turno.usuario("Mensaje 9"));
    }

    @Test
    @DisplayName("Tras un fallo de la IA, la consulta se conserva y se fusiona con la siguiente en el contexto")
    void unaConsultaFallidaSeFusionaConLaSiguiente() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "uno");
        when(clienteIa.consultar(anyList())).thenThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada"));
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json("dos"))).andExpect(status().isBadGateway());
        doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());
        enviar(yo, id, "tres");

        assertThat(ultimaConsulta()).containsExactly(
                Turno.usuario("uno"), Turno.asistente("Respuesta de prueba"), Turno.usuario("dos\n\ntres"));
    }

    @Test
    @DisplayName("CP-04: si la IA falla al crear la conversación, el reintento se hace dentro de ella sin duplicarla")
    void elReintentoNoDuplicaLaConversacion() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        org.mockito.Mockito.doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada"))
                .doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());

        String cuerpo = mvc.perform(post("/api/conversaciones").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("Primera consulta")))
                .andExpect(status().isBadGateway()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String id = com.jayway.jsonpath.JsonPath.read(cuerpo, "$.error.idConversacion");
        enviar(yo, id, "Primera consulta");

        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(jsonPath("$", hasSize(1)));
        assertThat(ultimaConsulta()).containsExactly(Turno.usuario("Primera consulta\n\nPrimera consulta"));
    }

    @Test
    @DisplayName("Privacidad: a la IA solo se le envía el texto de la conversación, no datos del usuario")
    void aLaIaNoSeLeEnvianDatosDelUsuario() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        crearConversacion(mvc, yo, "Consulta sin datos personales");
        Usuario u = usuarios.findBySub(sub).orElseThrow();

        assertThat(ultimaConsulta()).extracting(Turno::texto)
                .noneMatch(t -> t.contains(u.nombre()) || (u.correo() != null && t.contains(u.correo())));
    }

    @Test
    @DisplayName("CP-08: el historial de un usuario no muestra conversaciones de otro")
    void elHistorialNoFiltraEntreUsuarios() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        crearConversacion(mvc, a, "Caso reservado de la usuaria A");

        mvc.perform(get("/api/conversaciones").with(b)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/app").with(b)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Caso reservado de la usuaria A"))));
        mvc.perform(get("/api/conversaciones").with(a)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("CP-16: manipulando el identificador, el usuario B no puede leer ni escribir en la conversación de A")
    void noSePuedeAccederAConversacionesAjenas() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        String idDeA = crearConversacion(mvc, a, "Contenido confidencial de A");

        for (String variante : new String[] {idDeA, idDeA.toUpperCase(), idDeA + " ", " " + idDeA}) {
            mvc.perform(get("/api/conversaciones/" + variante.strip()).with(b)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.codigo").value("CONVERSACION_NO_ENCONTRADA"));
        }
        mvc.perform(get("/app/c/" + idDeA).with(b)).andExpect(status().isNotFound());

        mvc.perform(post("/api/conversaciones/" + idDeA + "/mensajes").with(b).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("Intento de intromisión")))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/conversaciones/" + idDeA).with(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mensajes", hasSize(2)))
                .andExpect(content().string(not(containsString("Intento de intromisión"))));
    }

    @Test
    @DisplayName("CP-16: ni un identificador inventado ni la existencia de una conversación ajena se distinguen")
    void ajenaEInexistenteSonIndistinguibles() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        String idDeA = crearConversacion(mvc, a, "Algo de A");

        String ajena = mvc.perform(get("/api/conversaciones/" + idDeA).with(b)).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        String inexistente = mvc.perform(get("/api/conversaciones/00000000-0000-4000-8000-000000000abc").with(b))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertThat(ajena).isEqualTo(inexistente);
    }

    @Test
    @DisplayName("CP-16: el cliente no puede crear una conversación a nombre de otro usuario")
    void elPropietarioNuncaSaleDelCliente() throws Exception {
        String subA = subNuevo();
        OidcLoginRequestPostProcessor a = sesion(subA);
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        mvc.perform(get("/api/yo").with(a)).andExpect(status().isOk());
        String idDeA = usuarios.findBySub(subA).orElseThrow().id().toString();

        mvc.perform(post("/api/conversaciones").with(b).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"texto\":\"Quiero colarla en A\",\"usuarioId\":\"" + idDeA + "\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/conversaciones").with(a)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/conversaciones").with(b)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("D10/CP-16: ni siquiera un administrador puede leer el contenido de las conversaciones de otros")
    void unAdministradorNoLeeConversacionesAjenas() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        String idDeA = crearConversacion(mvc, a, "Contenido privado de A");

        String subAdmin = subNuevo();
        usuarios.save(new Usuario(subAdmin, "Administradora", "admin-" + subAdmin.substring(subAdmin.length() - 6) + "@ejemplo.invalid", Rol.ADMIN));
        OidcLoginRequestPostProcessor admin = sesion(subAdmin);

        mvc.perform(get("/api/conversaciones/" + idDeA).with(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/app/c/" + idDeA).with(admin)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/conversaciones").with(admin)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Sin sesión, ninguna operación de conversaciones es accesible")
    void sinSesionNoHayAcceso() throws Exception {
        mvc.perform(get("/api/conversaciones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/conversaciones/00000000-0000-4000-8000-000000000001")).andExpect(status().isUnauthorized());
        mvc.perform(get("/app/c/00000000-0000-4000-8000-000000000001")).andExpect(status().is3xxRedirection());
    }
}
