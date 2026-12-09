package com.tizaia.administracion;

import static com.tizaia.AyudaPruebas.crearConversacion;
import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.RepositorioPlanes;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class AdministracionSaasTests {
    @Autowired
    MockMvc mvc;
    @Autowired
    RepositorioUsuarios usuarios;
    @Autowired
    RepositorioPlanes planes;
    @Autowired
    JdbcTemplate jdbc;

    private OidcLoginRequestPostProcessor nuevoAdmin() {
        String sub = subNuevo();
        usuarios.save(new Usuario(sub, "Administradora Prueba", "adm-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        return sesion(sub);
    }

    private OidcLoginRequestPostProcessor nuevoUsuario(String sub) throws Exception {
        OidcLoginRequestPostProcessor s = sesion(sub);
        mvc.perform(get("/api/yo").with(s)).andExpect(status().isOk());
        return s;
    }

    private UUID idDe(String sub) {
        return usuarios.findBySub(sub).orElseThrow().id();
    }

    private String cuerpoJson(String ruta, OidcLoginRequestPostProcessor s) throws Exception {
        return mvc.perform(get(ruta).with(s)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Registro público: la cuenta nueva recibe el rol USUARIO y el plan gratuito")
    void registroPublicoAsignaRolUsuarioYPlanGratuito() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(get("/api/yo").with(yo)).andExpect(jsonPath("$.rol").value("USUARIO"));
        mvc.perform(get("/api/suscripcion").with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.nombre").value("Gratuito")).andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.puedeConsultar").value(true));
    }

    @Test
    @DisplayName("El usuario común va a /app; el administrador, a /admin, y cada uno queda fuera del entorno del otro")
    void separacionDeEntornos() throws Exception {
        OidcLoginRequestPostProcessor usuario = sesion(subNuevo());
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        mvc.perform(get("/app").with(usuario)).andExpect(status().isOk());
        mvc.perform(get("/admin").with(usuario)).andExpect(status().isForbidden());
        mvc.perform(get("/app").with(admin)).andExpect(redirectedUrl("/admin"));
        mvc.perform(get("/app/ajustes/suscripcion").with(admin)).andExpect(redirectedUrl("/admin"));
        mvc.perform(get("/admin").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Panel general")))
                .andExpect(content().string(containsString("Suscripciones")))
                .andExpect(content().string(not(containsString("Nueva consulta"))));
        mvc.perform(get("/app/ajustes/suscripcion").with(usuario)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un usuario común recibe 403 en CADA operación administrativa de la API, aunque envíe una autoridad ROLE_ADMIN falsa")
    void usuarioNoEjecutaOperacionesAdministrativas() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo()).authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"));
        String id = UUID.randomUUID().toString();
        String json = "{}";
        mvc.perform(get("/api/admin/indicadores").with(yo)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/usuarios").with(yo)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/usuarios/" + id).with(yo)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/usuarios/" + id).with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/usuarios/" + id + "/suspender").with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/usuarios/" + id + "/reactivar").with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/usuarios/" + id).with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/planes").with(yo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/planes").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/planes/1").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/planes/1/activo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/suscripciones").with(yo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/suscripciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/suscripciones/" + id + "/activar").with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/suscripciones/" + id + "/renovar").with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/suscripciones/" + id + "/cancelar").with(yo).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/usuarios")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Ningún usuario puede cambiar su propio rol enviando un campo «rol» al perfil")
    void usuarioNoCambiaSuRol() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = nuevoUsuario(sub);
        mvc.perform(put("/api/yo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Ana Prueba\",\"institucion\":\"Colegio de Prueba\",\"rol\":\"ADMIN\",\"estado\":\"ACTIVA\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("USUARIO"));
        assertThat(usuarios.findBySub(sub).orElseThrow().rol()).isEqualTo(Rol.USUARIO);
        mvc.perform(get("/admin").with(yo)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("La suspensión surte efecto de inmediato (con la sesión abierta) y la reactivación restablece el acceso")
    void suspenderYReactivar() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = nuevoUsuario(sub);
        String id = idDe(sub).toString();

        mvc.perform(post("/api/admin/usuarios/" + id + "/suspender").with(admin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SUSPENDIDA"));

        mvc.perform(get("/api/conversaciones").with(usuario)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.codigo").value("CUENTA_SUSPENDIDA"));
        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("Hola")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("CUENTA_SUSPENDIDA"));
        mvc.perform(get("/app").with(usuario)).andExpect(redirectedUrl("/login?suspendida"));

        mvc.perform(post("/api/admin/usuarios/" + id + "/reactivar").with(admin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVA"));
        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("Hola otra vez")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("La administración protege a los administradores y a sí misma: no se suspenden ni se eliminan")
    void proteccionDeAdministradores() throws Exception {
        String subAdmin = subNuevo();
        usuarios.save(new Usuario(subAdmin, "Administradora Uno", "uno-" + subAdmin.substring(subAdmin.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        OidcLoginRequestPostProcessor admin = sesion(subAdmin);
        String idPropio = idDe(subAdmin).toString();

        mvc.perform(post("/api/admin/usuarios/" + idPropio + "/suspender").with(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("AUTOPROTECCION"));
        mvc.perform(delete("/api/admin/usuarios/" + idPropio).with(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("AUTOPROTECCION"));

        String subOtro = subNuevo();
        usuarios.save(new Usuario(subOtro, "Administradora Dos", "dos-" + subOtro.substring(subOtro.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        String idOtro = idDe(subOtro).toString();
        mvc.perform(post("/api/admin/usuarios/" + idOtro + "/suspender").with(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("ADMIN_PROTEGIDO"));
        mvc.perform(delete("/api/admin/usuarios/" + idOtro).with(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.codigo").value("ADMIN_PROTEGIDO"));
        assertThat(usuarios.findById(idDe(subOtro)).orElseThrow().estaActiva()).isTrue();
    }

    @Test
    @DisplayName("Eliminar una cuenta borra al usuario, sus conversaciones y sus suscripciones")
    void eliminarCuenta() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = nuevoUsuario(sub);
        crearConversacion(mvc, usuario, "Consulta que se borrará con la cuenta");
        UUID id = idDe(sub);

        mvc.perform(delete("/api/admin/usuarios/" + id).with(admin).with(csrf())).andExpect(status().isNoContent());

        assertThat(usuarios.findById(id)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversacion WHERE usuario_id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suscripcion WHERE usuario_id = ?", Integer.class, id)).isZero();
        mvc.perform(get("/api/admin/usuarios/" + id).with(admin)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("El detalle y las listas administrativas no incluyen el contenido de las conversaciones (D10)")
    void laAdministracionNoVeContenidoPrivado() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = nuevoUsuario(sub);
        String secreto = "Contenido confidencial del caso Zafiro-" + UUID.randomUUID();
        crearConversacion(mvc, usuario, secreto);
        String id = idDe(sub).toString();

        for (String ruta : new String[] {"/api/admin/usuarios", "/api/admin/usuarios/" + id, "/api/admin/indicadores",
                "/api/admin/suscripciones", "/admin", "/admin/usuarios", "/admin/usuarios/" + id, "/admin/suscripciones"}) {
            mvc.perform(get(ruta).with(admin)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("Zafiro"))));
        }
        mvc.perform(get("/api/admin/usuarios/" + id).with(admin)).andExpect(jsonPath("$.consultasEnElCiclo").value(1));
    }

    @Test
    @DisplayName("La lista de usuarios se busca por nombre o correo (sin tildes) y se filtra por estado y plan")
    void busquedaYFiltros() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        nuevoUsuario(sub);
        String id = idDe(sub).toString();
        mvc.perform(put("/api/admin/usuarios/" + id).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Zoraida Ñúñez\",\"institucion\":\"Colegio Búsqueda\"}")).andExpect(status().isOk());

        mvc.perform(get("/api/admin/usuarios").param("q", "zoraida nunez").with(admin))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')].nombre").value("Zoraida Ñúñez"));
        mvc.perform(get("/api/admin/usuarios").param("q", "zoraida nunez").param("estado", "SUSPENDIDA").with(admin))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')]").isEmpty());
        long gratuito = planes.findByPredeterminadoTrue().orElseThrow().id();
        mvc.perform(get("/api/admin/usuarios").param("q", "zoraida").param("planId", String.valueOf(gratuito)).with(admin))
                .andExpect(jsonPath("$[?(@.id=='" + id + "')].plan").value("Gratuito"));
        mvc.perform(get("/api/admin/usuarios").param("estado", "INVENTADO").with(admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/usuarios/no-es-un-uuid").with(admin)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("La edición administrativa valida en el servidor (lista de caracteres permitidos)")
    void edicionValida() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        nuevoUsuario(sub);
        String id = idDe(sub).toString();
        mvc.perform(put("/api/admin/usuarios/" + id).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"x'; DROP TABLE usuario;--\",\"institucion\":\"Colegio\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/usuarios/" + id).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Ana\",\"institucion\":\"<script>alert(1)</script>\"}")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Los indicadores se calculan con los datos reales: crecen con cada registro y suspensión")
    void indicadoresReales() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String antes = cuerpoJson("/api/admin/indicadores", admin);
        int totalAntes = JsonPath.read(antes, "$.usuariosTotales");
        int suspendidosAntes = JsonPath.read(antes, "$.usuariosSuspendidos");

        String sub = subNuevo();
        nuevoUsuario(sub);
        mvc.perform(post("/api/admin/usuarios/" + idDe(sub) + "/suspender").with(admin).with(csrf())).andExpect(status().isOk());

        String despues = cuerpoJson("/api/admin/indicadores", admin);
        assertThat((int) JsonPath.read(despues, "$.usuariosTotales")).isEqualTo(totalAntes + 1);
        assertThat((int) JsonPath.read(despues, "$.usuariosSuspendidos")).isEqualTo(suspendidosAntes + 1);
        mvc.perform(get("/api/admin/indicadores").with(admin))
                .andExpect(jsonPath("$.usuariosPorPlan[?(@.plan=='Gratuito')].usuarios").exists())
                .andExpect(jsonPath("$.registrosRecientes.length()").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.registrosRecientes[*].correo").value(hasItem(usuarios.findBySub(sub).orElseThrow().correo())));
    }

    @Test
    @DisplayName("Las operaciones administrativas exigen CSRF")
    void exigenCsrf() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        mvc.perform(post("/api/admin/usuarios/" + UUID.randomUUID() + "/suspender").with(admin))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("CSRF_INVALIDO"));
    }
}
