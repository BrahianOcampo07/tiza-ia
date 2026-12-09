package com.tizaia.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.PruebaIntegracion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
class PaginasLegalesTests {
    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("Los términos de uso se ven sin iniciar sesión")
    void terminosPublicos() throws Exception {
        mvc.perform(get("/terminos")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Términos de uso")))
                .andExpect(content().string(containsString("no es una asesoría jurídica")));
    }

    @Test
    @DisplayName("La política de privacidad se ve sin iniciar sesión y cita la ley de datos personales")
    void privacidadPublica() throws Exception {
        mvc.perform(get("/privacidad")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ley 1581 de 2012")))
                .andExpect(content().string(containsString("cifrado")));
    }
}
