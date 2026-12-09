package com.tizaia.api;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class InyeccionSqlTests {
    private static String cadena(String t) {
        return new tools.jackson.databind.json.JsonMapper().writeValueAsString(t);
    }

    private static final String CARGA = "'; DROP TABLE mensaje; --";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Una carga SQL en la consulta se guarda como texto y no altera la base")
    void cargaEnLaConsulta() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("x' OR '1'='1 " + CARGA))).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensaje WHERE autor = 'USUARIO' AND contenido LIKE ?", Integer.class,
                "%DROP TABLE mensaje%")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensaje", Integer.class)).isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("Una carga SQL en el perfil se rechaza por la lista de caracteres permitidos")
    void cargaEnElPerfil() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        mvc.perform(put("/api/yo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":" + cadena(CARGA) + ",\"institucion\":\"Colegio de Prueba\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/yo").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Ana Prueba\",\"institucion\":" + cadena("Colegio'); DELETE FROM usuario;--") + "}"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM institucion WHERE nombre LIKE ?", Integer.class,
                "%DELETE%")).isZero();
    }

    @Test
    @DisplayName("El código de la aplicación no arma SQL a mano: solo consultas derivadas (excepciones: el recifrado y las sumas de tokens, con consultas fijas parametrizadas)")
    void sinSqlManual() throws IOException {
        Pattern prohibido = Pattern.compile(
                "createNativeQuery|createQuery|JdbcTemplate|@Query|nativeQuery|java\\.sql\\.Statement|executeQuery|executeUpdate");
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java"))) {
            List<String> infractores = archivos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.toString().replace('\\', '/').endsWith("cifrado/RecifradoDeContenido.java"))
                    .filter(p -> !p.toString().replace('\\', '/').endsWith("tokens/RepositorioMovimientosTokens.java")).filter(p -> {
                try {
                    return prohibido.matcher(Files.readString(p)).find();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).map(Path::toString).toList();
            assertThat(infractores).as("archivos con SQL manual").isEmpty();
        }
    }
}
