package com.tizaia.auditoria;

/** Catálogo cerrado de hechos auditados: evita acciones inventadas por el cliente y da la etiqueta en español. */
public enum AccionAuditoria {
    USUARIO_EDITADO("Edición de usuario", "USUARIO"),
    USUARIO_SUSPENDIDO("Suspensión de usuario", "USUARIO"),
    USUARIO_REACTIVADO("Reactivación de usuario", "USUARIO"),
    USUARIO_ELIMINADO("Eliminación de usuario", "USUARIO"),
    PLAN_CREADO("Creación de plan", "PLAN"),
    PLAN_EDITADO("Edición de plan", "PLAN"),
    PLAN_ACTIVADO("Activación de plan", "PLAN"),
    PLAN_DESACTIVADO("Desactivación de plan", "PLAN"),
    SUSCRIPCION_ASIGNADA("Asignación de suscripción", "SUSCRIPCION"),
    SUSCRIPCION_ACTIVADA("Activación de suscripción", "SUSCRIPCION"),
    SUSCRIPCION_RENOVADA("Renovación de suscripción", "SUSCRIPCION"),
    SUSCRIPCION_CANCELADA("Cancelación de suscripción", "SUSCRIPCION"),
    TOKENS_ASIGNADOS("Tokens adicionales", "USUARIO"),
    ACCESO_DENEGADO("Acceso denegado a administración", "SISTEMA");

    private final String etiqueta;
    private final String entidad;

    AccionAuditoria(String etiqueta, String entidad) {
        this.etiqueta = etiqueta;
        this.entidad = entidad;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public String entidad() {
        return entidad;
    }

    public static String etiquetaDe(String codigo) {
        try {
            return valueOf(codigo).etiqueta;
        } catch (IllegalArgumentException | NullPointerException e) {
            return codigo;
        }
    }
}
