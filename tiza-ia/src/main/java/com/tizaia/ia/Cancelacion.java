package com.tizaia.ia;

/**
 * Se lanza desde el receptor de fragmentos cuando ya no hay a quién entregarlos (la persona detuvo la generación
 * o cerró la página). El cliente de IA deja de leer la respuesta del proveedor y devuelve lo recibido hasta entonces.
 */
public class Cancelacion extends RuntimeException {
    public Cancelacion() {
        super("Generación cancelada por quien consultaba", null, false, false);
    }
}
