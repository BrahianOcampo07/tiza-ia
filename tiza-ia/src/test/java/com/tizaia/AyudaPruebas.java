package com.tizaia;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

public final class AyudaPruebas {
    private AyudaPruebas() {
    }

    public static String subNuevo() {
        return "auth0|" + UUID.randomUUID();
    }

    public static OidcLoginRequestPostProcessor sesion(String sub) {
        return oidcLogin().idToken(t -> t.subject(sub).claim("name", "Persona " + sub.substring(sub.length() - 6))
                .claim("email", sub.substring(sub.length() - 6) + "@ejemplo.invalid").claim("email_verified", true));
    }

    public static String json(String texto) {
        return "{\"texto\":" + new tools.jackson.databind.json.JsonMapper().writeValueAsString(texto) + "}";
    }

    public static String crearConversacion(MockMvc mvc, OidcLoginRequestPostProcessor sesion, String texto) throws Exception {
        String cuerpo = mvc.perform(post("/api/conversaciones").with(sesion).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json(texto)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(cuerpo, "$.idConversacion");
    }
}
