package com.tizaia.conversaciones;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"spring.datasource.url=" + PruebaIntegracion.BD_EN_MEMORIA,
        "tiza.conversaciones.consultas-por-minuto=2"})
@AutoConfigureMockMvc
class LimiteDeConsultasTests {
    @Autowired
    private MockMvc mvc;

    private void consultar(OidcLoginRequestPostProcessor yo, int estadoEsperado) throws Exception {
        mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json("Consulta de prueba"))).andExpect(status().is(estadoEsperado));
    }

    @Test
    @DisplayName("CP-36: la tercera consulta del minuto responde 429 y otro usuario no se ve afectado")
    void laTerceraConsultaSeRechaza() throws Exception {
        OidcLoginRequestPostProcessor a = sesion(subNuevo());
        OidcLoginRequestPostProcessor b = sesion(subNuevo());
        consultar(a, 201);
        consultar(a, 201);
        mvc.perform(post("/api/conversaciones").with(a).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("Una más")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.codigo").value("DEMASIADAS_CONSULTAS"));
        consultar(b, 201);
    }
}
