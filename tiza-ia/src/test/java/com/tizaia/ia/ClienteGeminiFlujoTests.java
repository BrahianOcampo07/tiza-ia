package com.tizaia.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ClienteGeminiFlujoTests {
    private static final String URL_BASE = "https://proveedor.invalido/v1beta";
    private static final String URL_FLUJO = URL_BASE + "/models/modelo-de-prueba:streamGenerateContent?alt=sse";

    private static final String EVENTOS = """
            data: {"candidates":[{"content":{"parts":[{"text":"Primero "}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":"revisa el manual."}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":" Luego deja constancia."}]},"finishReason":"STOP"}],\
            "usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":5,"thoughtsTokenCount":2,"totalTokenCount":17},\
            "modelVersion":"modelo-de-prueba-001"}

            """;

    private MockRestServiceServer servidor;
    private ClienteGemini cliente;

    @BeforeEach
    void preparar() {
        RestClient.Builder constructor = RestClient.builder().baseUrl(URL_BASE);
        servidor = MockRestServiceServer.bindTo(constructor).build();
        cliente = new ClienteGemini(constructor.build(),
                new PropiedadesIa.Gemini(URL_BASE, "modelo-de-prueba", "clave-de-prueba-no-real", Duration.ofSeconds(5)));
    }

    @Test
    @DisplayName("Entrega cada fragmento a medida que llega y devuelve el texto completo con el uso real de tokens")
    void entregaLosFragmentosYElUso() {
        servidor.expect(requestTo(URL_FLUJO)).andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "clave-de-prueba-no-real"))
                .andRespond(withSuccess(EVENTOS, MediaType.TEXT_EVENT_STREAM));
        List<String> fragmentos = new ArrayList<>();

        RespuestaIa r = cliente.consultarEnFlujo(List.of(Turno.usuario("hola")), Instrucciones.SISTEMA, fragmentos::add);

        assertThat(fragmentos).containsExactly("Primero ", "revisa el manual.", " Luego deja constancia.");
        assertThat(r.texto()).isEqualTo("Primero revisa el manual. Luego deja constancia.");
        assertThat(r.tokensEntrada()).isEqualTo(10L);
        assertThat(r.tokensSalida()).isEqualTo(7L);
        assertThat(r.modelo()).isEqualTo("modelo-de-prueba-001");
        servidor.verify();
    }

    @Test
    @DisplayName("Si el receptor cancela, deja de leer y devuelve lo recibido, sin métricas (el cupo se estima)")
    void laCancelacionDevuelveLoRecibido() {
        servidor.expect(requestTo(URL_FLUJO)).andRespond(withSuccess(EVENTOS, MediaType.TEXT_EVENT_STREAM));
        List<String> fragmentos = new ArrayList<>();

        RespuestaIa r = cliente.consultarEnFlujo(List.of(Turno.usuario("hola")), Instrucciones.SISTEMA, f -> {
            fragmentos.add(f);
            throw new Cancelacion();
        });

        assertThat(fragmentos).containsExactly("Primero ");
        assertThat(r.texto()).isEqualTo("Primero ");
        assertThat(r.tieneMetricas()).isFalse();
    }

    @Test
    @DisplayName("Un error HTTP del proveedor se traduce a ErrorIa sin revelar detalles")
    void unErrorHttpSeTraduce() {
        servidor.expect(requestTo(URL_FLUJO)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("secreto-interno"));

        assertThatThrownBy(() -> cliente.consultarEnFlujo(List.of(Turno.usuario("hola")), Instrucciones.SISTEMA, f -> { }))
                .isInstanceOf(ErrorIa.class).hasMessageNotContaining("secreto-interno")
                .extracting(e -> ((ErrorIa) e).tipo()).isEqualTo(ErrorIa.Tipo.NO_DISPONIBLE);
    }

    @Test
    @DisplayName("Un flujo sin texto es una respuesta inválida")
    void unFlujoVacioEsInvalido() {
        servidor.expect(requestTo(URL_FLUJO)).andRespond(withSuccess("data: {\"candidates\":[]}\n\n", MediaType.TEXT_EVENT_STREAM));

        assertThatThrownBy(() -> cliente.consultarEnFlujo(List.of(Turno.usuario("hola")), Instrucciones.SISTEMA, f -> { }))
                .isInstanceOf(ErrorIa.class).extracting(e -> ((ErrorIa) e).tipo()).isEqualTo(ErrorIa.Tipo.RESPUESTA_INVALIDA);
    }
}
