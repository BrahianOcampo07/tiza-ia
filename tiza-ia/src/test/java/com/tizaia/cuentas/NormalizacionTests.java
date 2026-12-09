package com.tizaia.cuentas;

import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class NormalizacionTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private void guardarPerfil(String nombre, String institucion, String esperada) throws Exception {
        mvc.perform(put("/api/yo").with(sesion(subNuevo())).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"" + nombre + "\",\"institucion\":\"" + institucion + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.institucion").value(esperada));
    }

    @Test
    @DisplayName("Dos usuarios de la misma institución (aunque cambie la capitalización) comparten una sola fila")
    void institucionUnica() throws Exception {
        guardarPerfil("Ana Uno", "Colegio Normal", "Colegio Normal");
        guardarPerfil("Beto Dos", "colegio normal", "Colegio Normal");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM institucion WHERE LOWER(nombre) = 'colegio normal'",
                Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT u.institucion_id) FROM usuario u JOIN institucion i "
                + "ON i.id = u.institucion_id WHERE LOWER(i.nombre) = 'colegio normal'", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("La base rechaza un rol que no esté en su catálogo")
    void catalogoDeRoles() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO usuario (id, sub, nombre, rol, creado) "
                + "VALUES (RANDOM_UUID(), 'x|rol', 'Ana', 'SUPERADMIN', CURRENT_TIMESTAMP)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Las tablas esperadas existen y el texto de institución ya no está repetido en usuario")
    void esquema() {
        assertThat(jdbc.queryForList("SELECT LOWER(table_name) FROM information_schema.tables "
                + "WHERE table_schema = 'PUBLIC' OR table_schema = 'public'", String.class))
                .contains("usuario", "institucion", "conversacion", "mensaje", "rol", "autor_mensaje");
        assertThat(jdbc.queryForList("SELECT LOWER(column_name) FROM information_schema.columns "
                + "WHERE LOWER(table_name) = 'usuario'", String.class))
                .doesNotContain("institucion").contains("institucion_id");
    }
}
