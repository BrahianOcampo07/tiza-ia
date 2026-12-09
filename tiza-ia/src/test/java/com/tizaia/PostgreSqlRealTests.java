package com.tizaia;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@EnabledIfEnvironmentVariable(named = "TIZA_PG_URL", matches = ".+")
@SpringBootTest(properties = {"spring.datasource.url=${TIZA_PG_URL}", "spring.datasource.username=${TIZA_PG_USUARIO}",
        "spring.datasource.password=${TIZA_PG_CLAVE}",
        "tiza.cifrado.clave=clave-de-prueba-para-postgresql-con-mas-de-32-caracteres"})
@AutoConfigureMockMvc
class PostgreSqlRealTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RepositorioUsuarios usuarios;

    @Test
    @DisplayName("Las 7 migraciones se aplican en PostgreSQL y el modelo JPA las valida")
    void migracionesAplicadas() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success", Integer.class)).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM plan", Integer.class)).isPositive();
    }

    @Test
    @DisplayName("Crear y leer una consulta funciona en PostgreSQL y el contenido queda cifrado en la tabla")
    void consultaDeExtremoAExtremo() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("Consulta de prueba en PostgreSQL ñandú"))).andExpect(status().isCreated());
        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensaje WHERE contenido LIKE 'enc2:%'", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensaje WHERE contenido LIKE '%ñandú%'", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Tokens: el consumo se registra y las estadísticas de administración (agrupación por día, por usuario) funcionan en PostgreSQL")
    void tokensYEstadisticas() throws Exception {
        String subAdmin = subNuevo();
        usuarios.save(new Usuario(subAdmin, "Administradora PG", "pg-" + subAdmin.substring(subAdmin.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("Consulta para medir tokens en PostgreSQL"))).andExpect(status().isCreated());

        mvc.perform(get("/api/consumo").with(yo)).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.consumido").value(org.hamcrest.Matchers.greaterThan(0)));
        mvc.perform(get("/api/admin/tokens/resumen").with(sesion(subAdmin))).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.porDia.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.topUsuarios.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/admin/tokens/usuarios").with(sesion(subAdmin))).andExpect(status().isOk());
        mvc.perform(get("/api/admin/tokens/movimientos").with(sesion(subAdmin))).andExpect(status().isOk());
    }
}
