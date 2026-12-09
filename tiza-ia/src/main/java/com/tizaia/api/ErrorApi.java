package com.tizaia.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

public record ErrorApi(Detalle error) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detalle(String codigo, String mensaje, UUID idConversacion) {
    }

    public static ErrorApi de(String codigo, String mensaje) {
        return new ErrorApi(new Detalle(codigo, mensaje, null));
    }

    public static ErrorApi de(String codigo, String mensaje, UUID idConversacion) {
        return new ErrorApi(new Detalle(codigo, mensaje, idConversacion));
    }

    public String comoJson() {
        return "{\"error\":{\"codigo\":\"" + error.codigo() + "\",\"mensaje\":\"" + error.mensaje().replace("\"", "\\\"") + "\"}}";
    }
}
