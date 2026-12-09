package com.tizaia.ia;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Consulta a Google AI Studio (Gemini) mediante su API REST ({@code generateContent}).
 * La clave viaja solo en la cabecera {@code x-goog-api-key} desde el servidor. Al registrar un
 * fallo solo se anota el estado HTTP: nunca la clave, la consulta ni el cuerpo de la respuesta.
 */
public class ClienteGemini implements ClienteIA {
    private static final Logger registro = LoggerFactory.getLogger(ClienteGemini.class);

    private static final Duration ESPERA_TRAS_FALLO = Duration.ofMinutes(10);

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient cliente;
    private final PropiedadesIa.Gemini configuracion;
    private volatile Integer limiteEntrada;
    private volatile Instant proximoIntentoLimite = Instant.EPOCH;

    /** @param cliente ya configurado con la URL base y el tiempo máximo (ver {@link ConfiguracionIa}) */
    public ClienteGemini(RestClient cliente, PropiedadesIa.Gemini configuracion) {
        this.cliente = cliente;
        this.configuracion = configuracion;
    }

    @Override
    public String consultar(List<Turno> turnos) {
        return consultarConUso(turnos, Instrucciones.SISTEMA).texto();
    }

    @Override
    public RespuestaIa consultarConUso(List<Turno> turnos, String instruccionSistema) {
        Map<String, Object> cuerpo = cuerpoDe(turnos, instruccionSistema);
        RespuestaGemini respuesta;
        try {
            respuesta = cliente.post()
                    .uri("/models/{modelo}:generateContent", configuracion.modelo())
                    .header("x-goog-api-key", configuracion.clave())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .body(RespuestaGemini.class);
        } catch (RestClientResponseException e) {
            registro.warn("El proveedor de IA respondió con el estado HTTP {}", e.getStatusCode().value());
            throw new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "El proveedor de IA respondió con un error", e);
        } catch (ResourceAccessException e) {
            boolean agotado = esTiempoAgotado(e);
            registro.warn("No se pudo contactar al proveedor de IA ({})", agotado ? "tiempo agotado" : "error de red");
            throw new ErrorIa(agotado ? ErrorIa.Tipo.TIEMPO_AGOTADO : ErrorIa.Tipo.NO_DISPONIBLE,
                    agotado ? "El proveedor de IA superó el tiempo máximo" : "No se pudo contactar al proveedor de IA", e);
        }
        String texto = extraerTexto(respuesta);
        String modelo = respuesta.versionModelo() != null ? respuesta.versionModelo() : configuracion.modelo();
        return conUso(texto, respuesta.uso(), modelo);
    }

    @Override
    public RespuestaIa consultarEnFlujo(List<Turno> turnos, String instruccionSistema, Consumer<String> alFragmento) {
        Map<String, Object> cuerpo = cuerpoDe(turnos, instruccionSistema);
        try {
            return cliente.post()
                    .uri("/models/{modelo}:streamGenerateContent?alt=sse", configuracion.modelo())
                    .header("x-goog-api-key", configuracion.clave())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .body(cuerpo)
                    .exchange((peticion, respuesta) -> {
                        if (respuesta.getStatusCode().isError()) {
                            registro.warn("El proveedor de IA respondió con el estado HTTP {}", respuesta.getStatusCode().value());
                            throw new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "El proveedor de IA respondió con un error");
                        }
                        try (BufferedReader lector = new BufferedReader(new InputStreamReader(respuesta.getBody(), StandardCharsets.UTF_8))) {
                            return leerFlujo(lector, alFragmento);
                        }
                    }, true);
        } catch (ResourceAccessException e) {
            boolean agotado = esTiempoAgotado(e);
            registro.warn("No se pudo contactar al proveedor de IA ({})", agotado ? "tiempo agotado" : "error de red");
            throw new ErrorIa(agotado ? ErrorIa.Tipo.TIEMPO_AGOTADO : ErrorIa.Tipo.NO_DISPONIBLE,
                    agotado ? "El proveedor de IA superó el tiempo máximo" : "No se pudo contactar al proveedor de IA", e);
        }
    }

    private RespuestaIa leerFlujo(BufferedReader lector, Consumer<String> alFragmento) throws IOException {
        StringBuilder acumulado = new StringBuilder();
        Uso uso = null;
        String modelo = configuracion.modelo();
        try {
            for (String linea = lector.readLine(); linea != null; linea = lector.readLine()) {
                if (!linea.startsWith("data:")) {
                    continue;
                }
                RespuestaGemini evento = leerEvento(linea.substring(5).strip());
                if (evento == null) {
                    continue;
                }
                if (evento.uso() != null) {
                    uso = evento.uso();
                }
                if (evento.versionModelo() != null) {
                    modelo = evento.versionModelo();
                }
                String fragmento = textoDe(evento);
                if (!fragmento.isEmpty()) {
                    acumulado.append(fragmento);
                    alFragmento.accept(fragmento);
                }
            }
        } catch (Cancelacion c) {
            return new RespuestaIa(acumulado.toString(), null, null, modelo);
        } catch (IOException e) {
            registro.warn("Se cortó la conexión con el proveedor de IA durante la respuesta");
            throw new ErrorIa(esTiempoAgotado(e) ? ErrorIa.Tipo.TIEMPO_AGOTADO : ErrorIa.Tipo.NO_DISPONIBLE,
                    "Se interrumpió la respuesta del proveedor de IA", e);
        }
        if (acumulado.toString().isBlank()) {
            throw new ErrorIa(ErrorIa.Tipo.RESPUESTA_INVALIDA, "La respuesta del proveedor de IA está vacía");
        }
        return conUso(acumulado.toString().strip(), uso, modelo);
    }

    private static RespuestaGemini leerEvento(String json) {
        if (json.isEmpty() || "[DONE]".equals(json)) {
            return null;
        }
        try {
            return JSON.readValue(json, RespuestaGemini.class);
        } catch (JacksonException e) {
            throw new ErrorIa(ErrorIa.Tipo.RESPUESTA_INVALIDA, "Evento ilegible del proveedor de IA", e);
        }
    }

    private static String textoDe(RespuestaGemini evento) {
        if (evento.candidatos() == null || evento.candidatos().isEmpty() || evento.candidatos().get(0).contenido() == null
                || evento.candidatos().get(0).contenido().partes() == null) {
            return "";
        }
        StringBuilder texto = new StringBuilder();
        for (Parte parte : evento.candidatos().get(0).contenido().partes()) {
            if (parte.texto() != null) {
                texto.append(parte.texto());
            }
        }
        return texto.toString();
    }

    private static Map<String, Object> cuerpoDe(List<Turno> turnos, String instruccionSistema) {
        List<Map<String, Object>> contenidos = turnos.stream()
                .map(t -> Map.<String, Object>of(
                        "role", t.autor() == Turno.Autor.USUARIO ? "user" : "model",
                        "parts", List.of(Map.of("text", t.texto()))))
                .toList();
        return Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", instruccionSistema))),
                "contents", contenidos);
    }

    private static RespuestaIa conUso(String texto, Uso uso, String modelo) {
        if (uso == null || uso.entrada() == null) {
            return new RespuestaIa(texto, null, null, modelo);
        }
        long entrada = uso.entrada();
        long salida = uso.total() != null ? Math.max(0, uso.total() - entrada)
                : (uso.candidatos() == null ? 0 : uso.candidatos()) + (uso.razonamiento() == null ? 0 : uso.razonamiento());
        return new RespuestaIa(texto, entrada, salida, modelo);
    }

    @Override
    public OptionalInt limiteEntradaTokens() {
        Integer conocido = limiteEntrada;
        if (conocido != null) {
            return OptionalInt.of(conocido);
        }
        if (Instant.now().isBefore(proximoIntentoLimite)) {
            return OptionalInt.empty();
        }
        try {
            InformacionModelo info = cliente.get()
                    .uri("/models/{modelo}", configuracion.modelo())
                    .header("x-goog-api-key", configuracion.clave())
                    .retrieve()
                    .body(InformacionModelo.class);
            if (info != null && info.limiteEntrada() != null && info.limiteEntrada() > 0) {
                limiteEntrada = info.limiteEntrada();
                return OptionalInt.of(info.limiteEntrada());
            }
        } catch (RuntimeException e) {
            registro.warn("No se pudo consultar el límite de tokens del modelo; se usa el configurado");
        }
        proximoIntentoLimite = Instant.now().plus(ESPERA_TRAS_FALLO);
        return OptionalInt.empty();
    }

    private static String extraerTexto(RespuestaGemini respuesta) {
        if (respuesta == null || respuesta.candidatos() == null || respuesta.candidatos().isEmpty()) {
            throw new ErrorIa(ErrorIa.Tipo.RESPUESTA_INVALIDA, "El proveedor de IA no devolvió candidatos");
        }
        Contenido contenido = respuesta.candidatos().get(0).contenido();
        if (contenido == null || contenido.partes() == null) {
            throw new ErrorIa(ErrorIa.Tipo.RESPUESTA_INVALIDA, "La respuesta del proveedor de IA no tiene contenido");
        }
        StringBuilder texto = new StringBuilder();
        for (Parte parte : contenido.partes()) {
            if (parte.texto() != null) {
                texto.append(parte.texto());
            }
        }
        if (texto.toString().isBlank()) {
            throw new ErrorIa(ErrorIa.Tipo.RESPUESTA_INVALIDA, "La respuesta del proveedor de IA está vacía");
        }
        return texto.toString().strip();
    }

    private static boolean esTiempoAgotado(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException || t instanceof HttpTimeoutException) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespuestaGemini(@JsonProperty("candidates") List<Candidato> candidatos,
                           @JsonProperty("usageMetadata") Uso uso,
                           @JsonProperty("modelVersion") String versionModelo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Uso(@JsonProperty("promptTokenCount") Long entrada, @JsonProperty("candidatesTokenCount") Long candidatos,
               @JsonProperty("thoughtsTokenCount") Long razonamiento, @JsonProperty("totalTokenCount") Long total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record InformacionModelo(@JsonProperty("inputTokenLimit") Integer limiteEntrada) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candidato(@JsonProperty("content") Contenido contenido) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Contenido(@JsonProperty("parts") List<Parte> partes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Parte(@JsonProperty("text") String texto) {
    }
}
