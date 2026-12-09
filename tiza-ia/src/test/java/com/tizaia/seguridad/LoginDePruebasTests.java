package com.tizaia.seguridad;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

class LoginDePruebasTests {
    @Nested
    @PruebaIntegracion
    @DisplayName("Por defecto está apagado")
    class Apagado {
        @Autowired
        MockMvc mvc;

        @Test
        @DisplayName("sin activarlo, /login-pruebas responde 404 y las páginas privadas redirigen a Auth0")
        void apagadoPorDefecto() throws Exception {
            mvc.perform(post("/login-pruebas").with(csrf())).andExpect(status().isNotFound());
            mvc.perform(get("/app")).andExpect(redirectedUrl("/oauth2/authorization/auth0"));
            mvc.perform(get("/login")).andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                            .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("name=\"contrasena\""))));
        }
    }

    @Nested
    @SpringBootTest(properties = {"tiza.auth0.login-de-pruebas=true", "tiza.admin.correos=admin@ejemplo.invalid", "spring.datasource.url=" + PruebaIntegracion.BD_EN_MEMORIA})
    @AutoConfigureMockMvc
    @DisplayName("Activado y sin Auth0")
    class Activado {
        @Autowired
        MockMvc mvc;

        @Test
        @DisplayName("redirige al login de pruebas, abre sesión real y deja entrar a /app; el rol sigue saliendo de la base")
        void funcionaSinAuth0() throws Exception {
            mvc.perform(get("/app")).andExpect(redirectedUrl("/login"));
            mvc.perform(get("/login")).andExpect(status().isOk());
            var sesion = mvc.perform(post("/login-pruebas").param("correo", "Admin@Ejemplo.invalid").param("contrasena", "x").with(csrf()))
                    .andExpect(redirectedUrl("/app")).andReturn().getRequest().getSession();
            mvc.perform(get("/app").session((org.springframework.mock.web.MockHttpSession) sesion)).andExpect(redirectedUrl("/admin"));
            mvc.perform(get("/admin").session((org.springframework.mock.web.MockHttpSession) sesion)).andExpect(status().isOk());
            var comun = mvc.perform(post("/login-pruebas").param("correo", "rectora@ejemplo.invalid").param("contrasena", "x").with(csrf()))
                    .andReturn().getRequest().getSession();
            mvc.perform(get("/app").session((org.springframework.mock.web.MockHttpSession) comun)).andExpect(status().isOk());
            mvc.perform(get("/admin").session((org.springframework.mock.web.MockHttpSession) comun))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("un correo inválido o sin contraseña vuelve al formulario con error y no abre sesión")
        void rechazaDatosInvalidos() throws Exception {
            mvc.perform(post("/login-pruebas").param("correo", "no-es-correo").param("contrasena", "x").with(csrf()))
                    .andExpect(redirectedUrl("/login?error"));
            mvc.perform(post("/login-pruebas").param("correo", "a@b.co").with(csrf())).andExpect(redirectedUrl("/login?error"));
        }

        @Test
        @DisplayName("el POST exige token CSRF")
        void exigeCsrf() throws Exception {
            mvc.perform(post("/login-pruebas").param("correo", "a@b.co").param("contrasena", "x")).andExpect(status().isForbidden());
        }
    }

    @Nested
    @SpringBootTest(properties = {"tiza.auth0.login-de-pruebas=true", "tiza.auth0.dominio=ejemplo.invalid",
            "tiza.auth0.cliente-id=id", "tiza.auth0.cliente-secreto=secreto",
            "spring.datasource.url=" + PruebaIntegracion.BD_EN_MEMORIA})
    @AutoConfigureMockMvc
    @DisplayName("Activado pero con Auth0 configurado")
    class ConAuth0 {
        @Autowired
        MockMvc mvc;

        @Test
        @DisplayName("se desactiva solo: 404 y el inicio de sesión vuelve a ser el de Auth0")
        void sedesactivaSolo() throws Exception {
            mvc.perform(post("/login-pruebas").with(csrf())).andExpect(status().isNotFound());
            mvc.perform(get("/app")).andExpect(redirectedUrl("/oauth2/authorization/auth0"));
        }
    }
}
