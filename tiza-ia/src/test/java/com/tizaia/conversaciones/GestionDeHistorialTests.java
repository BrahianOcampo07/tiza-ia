package com.tizaia.conversaciones;

import static com.tizaia.AyudaPruebas.crearConversacion;
import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.RespuestaIa;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class GestionDeHistorialTests {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private RepositorioUsuarios usuarios;

    @Autowired
    private RepositorioConversaciones conversaciones;

    @Autowired
    private RepositorioMensajes mensajes;

    @Autowired
    private ServicioConsumo consumo;

    @MockitoBean
    private ClienteIA clienteIa;

    @BeforeEach
    void iaResponde() {
        when(clienteIa.consultar(anyList())).thenReturn("Respuesta de prueba");
        when(clienteIa.consultarConUso(anyList(), any())).thenReturn(RespuestaIa.sinMetricas("Respuesta de prueba"));
    }

    private void accion(OidcLoginRequestPostProcessor yo, String id, String accion, int estado) throws Exception {
        mvc.perform(post("/api/conversaciones/" + id + "/" + accion).with(yo).with(csrf())).andExpect(status().is(estado));
    }

    @Test
    @DisplayName("Archivar saca la conversación del historial, la lista como archivada y sigue siendo legible")
    void archivarYRestaurar() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta para archivar");
        crearConversacion(mvc, yo, "Consulta que se queda");

        accion(yo, id, "archivar", 204);
        accion(yo, id, "archivar", 204); // idempotente

        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titulo").value("Consulta que se queda"));
        mvc.perform(get("/api/conversaciones/archivadas").with(yo)).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.archivada").value(true)).andExpect(jsonPath("$.mensajes", hasSize(2)));

        accion(yo, id, "restaurar", 204);
        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/conversaciones/archivadas").with(yo)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Una conversación archivada no admite nuevas consultas hasta restaurarla (409)")
    void archivadaNoAdmiteMensajes() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta");
        accion(yo, id, "archivar", 204);

        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json("Otra")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("CONVERSACION_ARCHIVADA"));

        accion(yo, id, "restaurar", 204);
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json("Otra"))).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Eliminar borra la conversación y todos sus mensajes de forma permanente")
    void eliminarBorraTodo() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta para eliminar");
        UUID uuid = UUID.fromString(id);
        assertThat(mensajes.findByConversacionIdOrderByOrden(uuid)).hasSize(2);

        mvc.perform(delete("/api/conversaciones/" + id).with(yo).with(csrf())).andExpect(status().isNoContent());

        assertThat(mensajes.findByConversacionIdOrderByOrden(uuid)).isEmpty();
        assertThat(conversaciones.findAll()).noneMatch(c -> c.id().equals(uuid));
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/conversaciones/" + id).with(yo).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Se puede eliminar una conversación archivada")
    void eliminarUnaArchivada() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta");
        accion(yo, id, "archivar", 204);
        mvc.perform(delete("/api/conversaciones/" + id).with(yo).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/conversaciones/archivadas").with(yo)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Aislamiento: otra persona no puede archivar, restaurar ni eliminar (404 idéntico a inexistente)")
    void noSePuedeGestionarLoAjeno() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        String deA = crearConversacion(mvc, a, "Consulta privada de A");

        accion(b, deA, "archivar", 404);
        accion(b, deA, "restaurar", 404);
        mvc.perform(delete("/api/conversaciones/" + deA).with(b).with(csrf())).andExpect(status().isNotFound());
        accion(b, UUID.randomUUID().toString(), "archivar", 404);
        accion(b, "no-es-un-uuid", "archivar", 404);

        mvc.perform(get("/api/conversaciones/" + deA).with(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.archivada").value(false)).andExpect(jsonPath("$.mensajes", hasSize(2)));
        mvc.perform(get("/api/conversaciones/archivadas").with(b)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Las acciones exigen sesión y token CSRF")
    void exigenSesionYCsrf() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta");

        mvc.perform(post("/api/conversaciones/" + id + "/archivar").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/conversaciones/" + id).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/conversaciones/" + id + "/archivar").with(yo)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/conversaciones/" + id).with(yo)).andExpect(status().isForbidden());
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(jsonPath("$.archivada").value(false));
    }

    @Test
    @DisplayName("Eliminar una conversación no devuelve las consultas ya consumidas del cupo del plan")
    void eliminarNoDevuelveCupo() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        String id = crearConversacion(mvc, yo, "Primera");
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json("Segunda"))).andExpect(status().isCreated());
        UUID usuarioId = usuarios.findBySub(sub).orElseThrow().id();
        assertThat(consumo.consultasDesde(usuarioId, Instant.EPOCH)).isEqualTo(2);

        mvc.perform(delete("/api/conversaciones/" + id).with(yo).with(csrf())).andExpect(status().isNoContent());

        assertThat(consumo.consultasDesde(usuarioId, Instant.EPOCH)).isEqualTo(2);
    }

    private org.springframework.test.web.servlet.ResultActions renombrar(OidcLoginRequestPostProcessor yo, String id, String titulo) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/conversaciones/" + id)
                .with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"" + titulo + "\"}"));
    }

    @Test
    @DisplayName("Renombrar cambia el título, lo limpia, rechaza vacíos y excesos, y no altera la fecha de actividad")
    void renombrar() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, "Consulta original");
        Instant antes = conversaciones.findById(UUID.fromString(id)).orElseThrow().actualizada();

        renombrar(yo, id, "  Debido   proceso — caso 1  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Debido proceso — caso 1"));
        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(jsonPath("$[0].titulo").value("Debido proceso — caso 1"));
        assertThat(conversaciones.findById(UUID.fromString(id)).orElseThrow().actualizada()).isEqualTo(antes);

        renombrar(yo, id, "   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TITULO_VACIO"));
        renombrar(yo, id, "x".repeat(81)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("TITULO_LARGO"));
        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(jsonPath("$.titulo").value("Debido proceso — caso 1"));
    }

    @Test
    @DisplayName("Nadie puede renombrar la conversación de otra persona: 404 idéntico a inexistente")
    void renombrarAjenaEs404() throws Exception {
        OidcLoginRequestPostProcessor dueña = sesion(subNuevo());
        OidcLoginRequestPostProcessor intrusa = sesion(subNuevo());
        String id = crearConversacion(mvc, dueña, "Consulta privada");
        renombrar(intrusa, id, "Robada").andExpect(status().isNotFound());
        renombrar(dueña, UUID.randomUUID().toString(), "No existe").andExpect(status().isNotFound());
        mvc.perform(get("/api/conversaciones/" + id).with(dueña)).andExpect(jsonPath("$.titulo").value("Consulta privada"));
    }
}

