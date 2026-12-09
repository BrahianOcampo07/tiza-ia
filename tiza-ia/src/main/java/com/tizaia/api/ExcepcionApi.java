package com.tizaia.api;

import java.util.UUID;
import org.springframework.http.HttpStatus;

public class ExcepcionApi extends RuntimeException {
    private final HttpStatus estado;
    private final String codigo;
    private final UUID idConversacion;

    public ExcepcionApi(HttpStatus estado, String codigo, String mensaje) {
        this(estado, codigo, mensaje, null);
    }

    private ExcepcionApi(HttpStatus estado, String codigo, String mensaje, UUID idConversacion) {
        super(mensaje);
        this.estado = estado;
        this.codigo = codigo;
        this.idConversacion = idConversacion;
    }

    public ExcepcionApi conIdConversacion(UUID id) {
        return new ExcepcionApi(estado, codigo, getMessage(), id);
    }

    public HttpStatus estado() {
        return estado;
    }

    public String codigo() {
        return codigo;
    }

    public UUID idConversacion() {
        return idConversacion;
    }
}
