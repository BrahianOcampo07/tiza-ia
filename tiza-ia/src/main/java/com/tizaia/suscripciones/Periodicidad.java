package com.tizaia.suscripciones;

import java.time.temporal.ChronoUnit;

public enum Periodicidad {
    MENSUAL(ChronoUnit.MONTHS, "mes"),
    ANUAL(ChronoUnit.YEARS, "año");

    private final ChronoUnit unidad;
    private final String etiqueta;

    Periodicidad(ChronoUnit unidad, String etiqueta) {
        this.unidad = unidad;
        this.etiqueta = etiqueta;
    }

    public ChronoUnit unidad() {
        return unidad;
    }

    public String etiqueta() {
        return etiqueta;
    }
}
