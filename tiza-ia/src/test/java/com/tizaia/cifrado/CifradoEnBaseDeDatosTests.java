package com.tizaia.cifrado;

import static com.tizaia.AyudaPruebas.crearConversacion;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cifrado;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "tiza.cifrado.clave=clave-de-prueba-con-mas-de-32-caracteres!"})
@AutoConfigureMockMvc
class CifradoEnBaseDeDatosTests {
    private static final String CONSULTA = "Consulta confidencial sobre un proceso disciplinario";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("RF-14/15: la base guarda título y mensajes cifrados y el dueño los lee descifrados")
    void guardaCifradoYLeeEnClaro() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        String id = crearConversacion(mvc, yo, CONSULTA);

        List<String> mensajes = jdbc.queryForList("SELECT contenido FROM mensaje", String.class);
        List<String> titulos = jdbc.queryForList("SELECT titulo FROM conversacion", String.class);
        assertThat(mensajes).isNotEmpty().allMatch(m -> m.startsWith("enc2:") && !m.contains("disciplinario"));
        assertThat(titulos).isNotEmpty().allMatch(t -> t.startsWith("enc2:") && !t.contains("disciplinario"));

        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(status().isOk())
                .andExpect(content().string(containsString(CONSULTA)));
    }
}
