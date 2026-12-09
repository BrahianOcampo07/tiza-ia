package com.tizaia.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ClienteGeminiTests {
    private static final String CLAVE = "clave-de-prueba-no-real";
    private static final String URL_BASE = "https://proveedor.invalido/v1beta";

    private MockRestServiceServer servidor;
    private ClienteGemini cliente;

    @BeforeEach
    void preparar() {
        RestClient.Builder constructor = RestClient.builder().baseUrl(URL_BASE);
        servidor = MockRestServiceServer.bindTo(constructor).build();
        cliente = new ClienteGemini(constructor.build(),
                new PropiedadesIa.Gemini(URL_BASE, "modelo-de-prueba", CLAVE, Duration.ofSeconds(5)));
    }

    @Test
    @DisplayName("CP-02: envía la consulta con la clave en la cabecera y devuelve el texto de la respuesta")
    void devuelveElTextoDeLaRespuesta() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", CLAVE))
                .andExpect(jsonPath("$.contents[0].role").value("user"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("¿Qué debo revisar?"))
                .andExpect(jsonPath("$.system_instruction.parts[0].text").value(Instrucciones.SISTEMA))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[{"text":"Primero revisa el manual. "},{"text":"Luego deja constancia."}]},
                        "finishReason":"STOP"}],"usageMetadata":{"totalTokenCount":42}}""", MediaType.APPLICATION_JSON));

        assertThat(cliente.consultar(List.of(Turno.usuario("¿Qué debo revisar?"))))
                .isEqualTo("Primero revisa el manual. Luego deja constancia.");
        servidor.verify();
    }

    @Test
    @DisplayName("Tokens: se leen las métricas reales del proveedor (entrada, salida con razonamiento y modelo)")
    void leeLasMetricasDeUso() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[{"text":"Respuesta"}]}}],
                        "usageMetadata":{"promptTokenCount":120,"candidatesTokenCount":30,"thoughtsTokenCount":50,"totalTokenCount":200},
                        "modelVersion":"modelo-de-prueba-001"}""", MediaType.APPLICATION_JSON));

        RespuestaIa r = cliente.consultarConUso(List.of(Turno.usuario("hola")), Instrucciones.RESUMEN);

        assertThat(r.texto()).isEqualTo("Respuesta");
        assertThat(r.tokensEntrada()).isEqualTo(120L);
        assertThat(r.tokensSalida()).isEqualTo(80L);
        assertThat(r.modelo()).isEqualTo("modelo-de-prueba-001");
        servidor.verify();
    }

    @Test
    @DisplayName("Tokens: sin usageMetadata la respuesta no trae métricas (se estimarán y se marcarán)")
    void sinMetricasDelProveedor() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hola\"}]}}]}", MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarConUso(List.of(Turno.usuario("hola")), Instrucciones.SISTEMA).tieneMetricas()).isFalse();
    }

    @Test
    @DisplayName("Contexto: la ventana técnica del modelo se consulta una vez y se guarda")
    void leeLaVentanaDelModelo() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"inputTokenLimit\":1048576}", MediaType.APPLICATION_JSON));

        assertThat(cliente.limiteEntradaTokens()).hasValue(1_048_576);
        assertThat(cliente.limiteEntradaTokens()).hasValue(1_048_576);
        servidor.verify();
    }

    @Test
    @DisplayName("Contexto: si el proveedor no informa la ventana, no se inventa un valor")
    void sinVentanaDelModelo() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(cliente.limiteEntradaTokens()).isEmpty();
    }

    @Test
    @DisplayName("RF-03: la conversación completa viaja a Gemini con los roles user y model, en orden")
    void enviaElContextoCompleto() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andExpect(jsonPath("$.contents.length()").value(3))
                .andExpect(jsonPath("$.contents[0].role").value("user"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("Primera"))
                .andExpect(jsonPath("$.contents[1].role").value("model"))
                .andExpect(jsonPath("$.contents[1].parts[0].text").value("Respuesta uno"))
                .andExpect(jsonPath("$.contents[2].role").value("user"))
                .andExpect(jsonPath("$.contents[2].parts[0].text").value("Segunda"))
                .andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Respuesta dos\"}]}}]}",
                        MediaType.APPLICATION_JSON));

        assertThat(cliente.consultar(List.of(Turno.usuario("Primera"), Turno.asistente("Respuesta uno"),
                Turno.usuario("Segunda")))).isEqualTo("Respuesta dos");
        servidor.verify();
    }

    @Test
    @DisplayName("CP-04: un error HTTP del proveedor (cuota, servicio) se traduce a NO_DISPONIBLE sin revelar la clave")
    void errorHttpDelProveedorEsNoDisponible() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"cuota agotada para " + CLAVE + "\"}}"));

        assertThatThrownBy(() -> cliente.consultar(List.of(Turno.usuario("hola"))))
                .isInstanceOfSatisfying(ErrorIa.class, e -> {
                    assertThat(e.tipo()).isEqualTo(ErrorIa.Tipo.NO_DISPONIBLE);
                    assertThat(e.getMessage()).doesNotContain(CLAVE);
                });
    }

    @Test
    @DisplayName("CP-04: si el proveedor supera el tiempo máximo se traduce a TIEMPO_AGOTADO")
    void tiempoAgotado() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> cliente.consultar(List.of(Turno.usuario("hola"))))
                .isInstanceOfSatisfying(ErrorIa.class, e -> assertThat(e.tipo()).isEqualTo(ErrorIa.Tipo.TIEMPO_AGOTADO));
    }

    @Test
    @DisplayName("CP-04: un fallo de red distinto del tiempo agotado es NO_DISPONIBLE")
    void falloDeRed() {
        servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                .andRespond(withException(new java.io.IOException("Conexión rechazada")));

        assertThatThrownBy(() -> cliente.consultar(List.of(Turno.usuario("hola"))))
                .isInstanceOfSatisfying(ErrorIa.class, e -> assertThat(e.tipo()).isEqualTo(ErrorIa.Tipo.NO_DISPONIBLE));
    }

    @Test
    @DisplayName("CP-04: respuestas sin candidatos, sin texto o bloqueadas son RESPUESTA_INVALIDA")
    void respuestasInutilizables() {
        for (String cuerpo : new String[] {
                "{}",
                "{\"candidates\":[]}",
                "{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}",
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"   \"}]}}]}",
                "{\"promptFeedback\":{\"blockReason\":\"OTHER\"}}"}) {
            servidor.reset();
            servidor.expect(requestTo(URL_BASE + "/models/modelo-de-prueba:generateContent"))
                    .andRespond(withSuccess(cuerpo, MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> cliente.consultar(List.of(Turno.usuario("hola"))))
                    .as("cuerpo: %s", cuerpo)
                    .isInstanceOfSatisfying(ErrorIa.class,
                            e -> assertThat(e.tipo()).isEqualTo(ErrorIa.Tipo.RESPUESTA_INVALIDA));
        }
    }

    @Test
    @DisplayName("CP-03: la configuración no revela la clave al imprimirse")
    void laConfiguracionOcultaLaClave() {
        PropiedadesIa.Gemini configuracion = new PropiedadesIa.Gemini(URL_BASE, "modelo", CLAVE, Duration.ofSeconds(5));
        assertThat(configuracion.toString()).doesNotContain(CLAVE).contains("(oculta)");
    }
}
