package com.tizaia.administracion;

import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/** Ordenar y paginar las tablas de administración, y el módulo de auditoría. */
@PruebaIntegracion
class TablasYAuditoriaTests {
    @Autowired
    MockMvc mvc;
    @Autowired
    RepositorioUsuarios usuarios;

    private OidcLoginRequestPostProcessor nuevoAdmin() {
        String sub = subNuevo();
        usuarios.save(new Usuario(sub, "Administradora Auditada", "aud-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        return sesion(sub);
    }

    private UUID crearUsuario(String nombre) {
        String sub = subNuevo();
        return usuarios.save(new Usuario(sub, nombre, "u-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid", Rol.USUARIO)).id();
    }

    private String pagina(String ruta, OidcLoginRequestPostProcessor s) throws Exception {
        return mvc.perform(get(ruta).with(s)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static int posicion(String html, String texto) {
        int i = html.indexOf(texto);
        assertThat(i).as("«%s» debe aparecer en la página", texto).isGreaterThanOrEqualTo(0);
        return i;
    }

    @Test
    @DisplayName("Usuarios: ordena por columna en ambos sentidos, pagina de 10 en 10 y conserva el filtro entre páginas")
    void usuariosOrdenadosYPaginados() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String marca = "Zeta" + UUID.randomUUID().toString().substring(0, 6);
        for (int i = 1; i <= 12; i++) {
            crearUsuario(marca + " %02d".formatted(i));
        }
        String base = "/admin/usuarios?q=" + marca;

        String ascendente = pagina(base + "&orden=nombre&dir=asc", admin);
        assertThat(ascendente).contains("Mostrando 1–10 de 12").contains("Página 1 de 2").contains(marca + " 01").doesNotContain(marca + " 11");
        assertThat(posicion(ascendente, marca + " 01")).isLessThan(posicion(ascendente, marca + " 02"));
        assertThat(ascendente).contains("aria-sort=\"ascending\"");

        String descendente = pagina(base + "&orden=nombre&dir=desc", admin);
        assertThat(posicion(descendente, marca + " 12")).isLessThan(posicion(descendente, marca + " 11"));
        assertThat(descendente).contains("aria-sort=\"descending\"");

        String segunda = pagina(base + "&orden=nombre&dir=asc&pagina=2", admin);
        assertThat(segunda).contains("Mostrando 11–12 de 12").contains("Página 2 de 2").contains(marca + " 11").contains(marca + " 12")
                .doesNotContain(marca + " 01");
        // Los enlaces de la segunda página conservan el filtro y el orden.
        assertThat(segunda).contains("q=" + marca).contains("orden=nombre");
    }

    @Test
    @DisplayName("Un orden, un tamaño o una página inválidos no rompen la tabla: se usan los valores por defecto o el rango válido")
    void parametrosInvalidosSeNormalizan() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        mvc.perform(get("/admin/usuarios?orden=nombre;DROP TABLE usuario&dir=sideways&tamano=100000&pagina=-4").with(admin))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Página 1 de")));
        mvc.perform(get("/admin/usuarios?pagina=9999").with(admin)).andExpect(status().isOk());
        mvc.perform(get("/admin/suscripciones?orden=precio&dir=desc&tamano=25").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-sort=\"descending\"")));
        mvc.perform(get("/admin/suscripciones?orden=xyz&tamano=7").with(admin)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Las acciones administrativas quedan en la auditoría con quién, qué, sobre quién y cuándo")
    void accionesAuditadas() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        UUID id = crearUsuario("Persona Auditada " + UUID.randomUUID().toString().substring(0, 6));
        String correo = usuarios.findById(id).orElseThrow().correo();

        mvc.perform(post("/api/admin/usuarios/" + id + "/suspender").with(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/admin/usuarios/" + id + "/reactivar").with(admin).with(csrf())).andExpect(status().isOk());

        String respuesta = pagina("/api/admin/auditoria?q=" + correo + "&orden=momento&dir=asc", admin);
        List<String> acciones = JsonPath.read(respuesta, "$.elementos[*].accion");
        assertThat(acciones).containsExactly("USUARIO_SUSPENDIDO", "USUARIO_REACTIVADO");
        assertThat((String) JsonPath.read(respuesta, "$.elementos[0].actor")).startsWith("aud-");
        assertThat((String) JsonPath.read(respuesta, "$.elementos[0].objetivo")).isEqualTo(correo);
        assertThat((String) JsonPath.read(respuesta, "$.elementos[0].resultado")).isEqualTo("EXITO");

        // La vista HTML muestra el registro con su etiqueta en español.
        assertThat(pagina("/admin/auditoria?q=" + correo, admin)).contains("Suspensión de usuario").contains("Reactivación de usuario");
    }

    @Test
    @DisplayName("Una acción rechazada (por ejemplo, suspenderse a sí mismo) no se registra como realizada")
    void accionFallidaNoSeAudita() throws Exception {
        String sub = subNuevo();
        String correo = "yo-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid";
        usuarios.save(new Usuario(sub, "Admin Autoprotegida", correo, Rol.ADMIN));
        OidcLoginRequestPostProcessor admin = sesion(sub);
        UUID propio = usuarios.findBySub(sub).orElseThrow().id();

        mvc.perform(post("/api/admin/usuarios/" + propio + "/suspender").with(admin).with(csrf())).andExpect(status().isConflict());

        assertThat((int) JsonPath.read(pagina("/api/admin/auditoria?q=" + correo, admin), "$.total")).isZero();
    }

    @Test
    @DisplayName("Un usuario sin permiso no ve la auditoría, y su intento queda registrado como denegado")
    void accesoDenegadoSeAuditaYNoSeLee() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        String correo = "intruso-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid";
        usuarios.save(new Usuario(sub, "Intruso", correo, Rol.USUARIO));
        OidcLoginRequestPostProcessor intruso = sesion(sub);

        mvc.perform(get("/api/admin/auditoria").with(intruso)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/auditoria").with(intruso)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/auditoria")).andExpect(status().isUnauthorized());

        String respuesta = pagina("/api/admin/auditoria?q=" + correo + "&resultado=DENEGADO", admin);
        assertThat((int) JsonPath.read(respuesta, "$.total")).isEqualTo(1); // el segundo intento inmediato no repite la fila
        assertThat((String) JsonPath.read(respuesta, "$.elementos[0].accion")).isEqualTo("ACCESO_DENEGADO");
    }

    @Test
    @DisplayName("La auditoría es de solo lectura: no hay forma de crear, editar ni borrar registros por la API")
    void soloLectura() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        mvc.perform(post("/api/admin/auditoria").with(admin).with(csrf())).andExpect(status().isMethodNotAllowed());
        mvc.perform(put("/api/admin/auditoria").with(admin).with(csrf())).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/admin/auditoria").with(admin).with(csrf())).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/admin/auditoria/" + UUID.randomUUID()).with(admin).with(csrf()))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Los filtros de la auditoría validan sus valores y el texto buscado no actúa como comodín")
    void filtrosSeguros() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        UUID id = crearUsuario("Filtro " + UUID.randomUUID().toString().substring(0, 6));
        mvc.perform(post("/api/admin/usuarios/" + id + "/suspender").with(admin).with(csrf())).andExpect(status().isOk());

        mvc.perform(get("/api/admin/auditoria?accion=NO_EXISTE").with(admin)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.codigo").value("ACCION_INVALIDA"));
        mvc.perform(get("/api/admin/auditoria?resultado=TAL_VEZ").with(admin)).andExpect(status().isBadRequest());
        // «%» y «_» se buscan como caracteres literales: ninguna fila los contiene.
        assertThat((int) JsonPath.read(pagina("/api/admin/auditoria?q=%25", admin), "$.total")).isZero();
        assertThat((int) JsonPath.read(pagina("/api/admin/auditoria?q=_", admin), "$.total")).isZero();
        // Rango de fechas que no incluye hoy.
        assertThat((int) JsonPath.read(pagina("/api/admin/auditoria?desde=2000-01-01&hasta=2000-01-31", admin), "$.total")).isZero();
        assertThat((int) JsonPath.read(pagina("/api/admin/auditoria?accion=USUARIO_SUSPENDIDO", admin), "$.total")).isPositive();
        // La vista tolera un filtro manipulado y no falla.
        mvc.perform(get("/admin/auditoria?accion=NO_EXISTE&desde=ayer").with(admin)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("La auditoría pagina de 10 en 10 y ordena por fecha o por persona")
    void auditoriaPaginada() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String marca = "Pag" + UUID.randomUUID().toString().substring(0, 6);
        UUID id = crearUsuario(marca);
        for (int i = 0; i < 6; i++) {
            mvc.perform(post("/api/admin/usuarios/" + id + "/suspender").with(admin).with(csrf())).andExpect(status().isOk());
            mvc.perform(post("/api/admin/usuarios/" + id + "/reactivar").with(admin).with(csrf())).andExpect(status().isOk());
        }
        String correo = usuarios.findById(id).orElseThrow().correo();
        String primera = pagina("/api/admin/auditoria?q=" + correo, admin);
        assertThat((int) JsonPath.read(primera, "$.total")).isEqualTo(12);
        assertThat((int) JsonPath.read(primera, "$.totalPaginas")).isEqualTo(2);
        assertThat((List<?>) JsonPath.read(primera, "$.elementos")).hasSize(10);
        assertThat((List<?>) JsonPath.read(pagina("/api/admin/auditoria?q=" + correo + "&pagina=2", admin), "$.elementos")).hasSize(2);
        assertThat((List<?>) JsonPath.read(pagina("/api/admin/auditoria?q=" + correo + "&tamano=25", admin), "$.elementos")).hasSize(12);
        // Por defecto, lo más reciente primero.
        assertThat((String) JsonPath.read(primera, "$.elementos[0].accion")).isEqualTo("USUARIO_REACTIVADO");
        assertThat((String) JsonPath.read(pagina("/api/admin/auditoria?q=" + correo + "&orden=momento&dir=asc", admin), "$.elementos[0].accion"))
                .isEqualTo("USUARIO_SUSPENDIDO");
        mvc.perform(get("/admin/auditoria?q=" + correo).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Página 1 de 2"))).andExpect(content().string(not(containsString("undefined"))));
    }
}
