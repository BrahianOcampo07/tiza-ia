package com.tizaia.tokens;

public enum TipoMovimiento {
    RESERVA,
    CONSUMO,
    RESUMEN,
    ASIGNACION;

    public boolean esConsumo() {
        return this == CONSUMO || this == RESUMEN;
    }
}
