package com.tizaia.cuentas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@com.tizaia.PruebaIntegracion
class UsuariosYSeguridadTests {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private RepositorioUsuarios repositorio;

    @Autowired
    private Environment entorno;

    private static OidcLoginRequestPostProcessor sesionDe(String sub, String nombre, String correo, boolean verificado) {
        return oidcLogin().idToken(t -> t.subject(sub).claim("name", nombre).claim("email", correo)
                .claim("email_verified", verificado));
    }

    private static String sub() {
        return "auth0|" + UUID.randomUUID();
    }

    @Test
    @DisplayName("CP-11: sin sesión, una página privada redirige al inicio de sesión de Auth0")
    void paginaPrivadaRedirigeAlLogin() throws Exception {
        mvc.perform(get("/app")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/oauth2/authorization/auth0"));
        mvc.perform(get("/app/perfil")).andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("CP-11: sin sesión, la API responde 401 con el formato de error único")
    void apiSinSesionDa401() throws Exception {
        mvc.perform(get("/api/yo")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.codigo").value("NO_AUTENTICADO"));
        mvc.perform(get("/api/conversaciones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/usuarios")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Las páginas públicas y los recursos estáticos no exigen sesión")
    void recursosPublicos() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/css/app.css")).andExpect(status().isOk());
        mvc.perform(get("/js/api.js")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("CP-09: el primer acceso crea el usuario local con rol USUARIO y sin duplicarlo después")
    void primerAccesoCreaElUsuario() throws Exception {
        String sub = sub();
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/yo").with(sesionDe(sub, "Rectora de Prueba", "rectora@ejemplo.invalid", true)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.nombre").value("Rectora de Prueba"))
                    .andExpect(jsonPath("$.rol").value("USUARIO"))
                    .andExpect(jsonPath("$.perfilCompleto").value(false));
        }
        assertThat(repositorio.findBySub(sub)).isPresent();
        assertThat(repositorio.findAll().stream().filter(u -> u.sub().equals(sub))).hasSize(1);
    }

    @Test
    @DisplayName("CP-09/CP-10: el perfil se completa con nombre e institución; datos vacíos o demasiado largos se rechazan")
    void actualizarPerfil() throws Exception {
        OidcLoginRequestPostProcessor sesion = sesionDe(sub(), "Directivo de Prueba", "directivo@ejemplo.invalid", true);

        mvc.perform(put("/api/yo").with(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"  Directivo   Docente \",\"institucion\":\"Colegio de Prueba\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Directivo Docente"))
                .andExpect(jsonPath("$.institucion").value("Colegio de Prueba"))
                .andExpect(jsonPath("$.perfilCompleto").value(true));

        mvc.perform(put("/api/yo").with(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"   \",\"institucion\":\"Colegio\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("PERFIL_INCOMPLETO"));
        mvc.perform(put("/api/yo").with(sesion).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"institucion\":\"" + "x".repeat(151) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.codigo").value("PERFIL_MUY_LARGO"));
    }

    @Test
    @DisplayName("CP-38: una petición que modifica datos sin token CSRF se rechaza con 403")
    void sinCsrfSeRechaza() throws Exception {
        OidcLoginRequestPostProcessor sesion = sesionDe(sub(), "Persona", "persona@ejemplo.invalid", true);
        mvc.perform(put("/api/yo").with(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"institucion\":\"Colegio\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("CSRF_INVALIDO"));
        mvc.perform(post("/api/conversaciones").with(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"texto\":\"hola\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("CSRF_INVALIDO"));
    }

    @Test
    @DisplayName("CP-38: la cookie de sesión es HttpOnly y SameSite, y la sesión caduca")
    void configuracionDeLaCookieDeSesion() {
        assertThat(entorno.getProperty("server.servlet.session.cookie.http-only")).isEqualTo("true");
        assertThat(entorno.getProperty("server.servlet.session.cookie.same-site")).isEqualTo("lax");
        assertThat(entorno.getProperty("server.servlet.session.timeout")).isNotBlank();
    }

    @Test
    @DisplayName("CP-15: un usuario sin rol ADMIN recibe 403 en la administración")
    void usuarioNoAdministra() throws Exception {
        mvc.perform(get("/api/admin/usuarios").with(sesionDe(sub(), "Persona", "persona@ejemplo.invalid", true)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("SIN_PERMISO"));
    }

    @Test
    @DisplayName("CP-15: el rol no se toma de la sesión ni del cliente: una autoridad ROLE_ADMIN falsa no concede acceso")
    void autoridadFalsaNoConcedeAcceso() throws Exception {
        mvc.perform(get("/api/admin/usuarios")
                        .with(sesionDe(sub(), "Impostor", "impostor@ejemplo.invalid", true)
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("RF-08: la página de administración responde 403 a un usuario común y no es accesible sin sesión")
    void paginaDeAdministracionExigeRolAdmin() throws Exception {
        for (String ruta : new String[] {"/admin", "/admin/usuarios", "/admin/suscripciones"}) {
            mvc.perform(get(ruta).with(sesionDe(sub(), "Persona", "persona@ejemplo.invalid", true)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(ruta)).andExpect(status().is3xxRedirection());
        }
    }

    @Test
    @DisplayName("RF-08: la administradora ve la lista de personas, sin contenido de conversaciones")
    void paginaDeAdministracionParaAdmin() throws Exception {
        String sub = sub();
        repositorio.save(new Usuario(sub, "Administradora Pagina", "admin-pagina@ejemplo.invalid", Rol.ADMIN));
        mvc.perform(get("/admin/usuarios").with(sesionDe(sub, "Administradora Pagina", "admin-pagina@ejemplo.invalid", true)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("admin-pagina@ejemplo.invalid")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Respuesta orientativa"))));
    }

    @Test
    @DisplayName("RF-12: la página de planes es pública, informativa y sin formularios de pago")
    void paginaDePlanesEsPublica() throws Exception {
        mvc.perform(get("/planes")).andExpect(status().isOk())
                .andExpect(content().string(containsString("$20.000")))
                .andExpect(content().string(containsString("$100.000")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("<form"))));
    }

    @Test
    @DisplayName("CP-15: un administrador (rol en la base) puede listar usuarios, sin contenido de conversaciones")
    void administradorListaUsuarios() throws Exception {
        String sub = sub();
        repositorio.save(new Usuario(sub, "Administradora de Prueba", "admin@ejemplo.invalid", Rol.ADMIN));
        mvc.perform(get("/api/admin/usuarios").with(sesionDe(sub, "Administradora de Prueba", "admin@ejemplo.invalid", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.correo=='admin@ejemplo.invalid')].rol").value("ADMIN"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("mensajes"))));
    }

    @Test
    @DisplayName("CP-13: cerrar sesión exige CSRF y, sin Auth0, vuelve al inicio del mismo servidor (ruta relativa, sin fijar puerto)")
    void cierreDeSesion() throws Exception {
        OidcLoginRequestPostProcessor sesion = sesionDe(sub(), "Persona", "persona@ejemplo.invalid", true);
        mvc.perform(post("/logout").with(sesion)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").with(sesion).with(csrf())).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    @DisplayName("CP-25: la tabla de usuarios no tiene columnas de contraseña ni de datos de pago")
    void sinContrasenasNiDatosDePago() {
        for (java.lang.reflect.Field campo : Usuario.class.getDeclaredFields()) {
            assertThat(campo.getName().toLowerCase()).doesNotContain("clave", "contrase", "password", "tarjeta", "pago");
        }
    }

    @Test
    @DisplayName("El perfil se muestra en la ventana de ajustes con el nombre del usuario; /app/perfil la abre")
    void paginaDePerfil() throws Exception {
        mvc.perform(get("/app/ajustes/cuenta").with(sesionDe(sub(), "Persona Visible", "visible@ejemplo.invalid", true)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Persona Visible")))
                .andExpect(content().string(containsString("id=\"formulario-perfil\"")));
        mvc.perform(get("/app/perfil").with(sesionDe(sub(), "Persona Visible", "visible@ejemplo.invalid", true)))
                .andExpect(redirectedUrl("/app?ajustes=cuenta"));
    }
}
