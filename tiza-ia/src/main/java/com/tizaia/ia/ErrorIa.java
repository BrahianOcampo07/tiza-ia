package com.tizaia.ia;

public class ErrorIa extends RuntimeException {
    public enum Tipo {
        NO_DISPONIBLE,
        TIEMPO_AGOTADO,
        RESPUESTA_INVALIDA
    }

    private final Tipo tipo;

    public ErrorIa(Tipo tipo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.tipo = tipo;
    }

    public ErrorIa(Tipo tipo, String mensaje) {
        this(tipo, mensaje, null);
    }

    public Tipo tipo() {
        return tipo;
    }
}
