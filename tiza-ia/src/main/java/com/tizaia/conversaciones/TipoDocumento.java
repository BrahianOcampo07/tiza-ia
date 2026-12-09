package com.tizaia.conversaciones;

/** Documentos que se pueden redactar a partir de un caso (RF-05). La guía de estructura la define el servidor. */
public enum TipoDocumento {
    RESOLUCION("Resolución rectoral",
            "encabezado con institución, número y fecha; título; CONSIDERANDO (hechos y fundamentos); RESUELVE en artículos "
                    + "numerados, incluidos los recursos que procedan y la vigencia; COMUNÍQUESE Y CÚMPLASE; firma"),
    ACTA("Acta de reunión o de actuación",
            "encabezado con número, fecha, lugar y asistentes por cargo; objetivo; hechos; desarrollo; compromisos con "
                    + "responsable y plazo; cierre y firmas"),
    RESPUESTA("Respuesta a una petición",
            "ciudad y fecha; destinatario; asunto; saludo; respuesta punto por punto con su fundamento; recursos o pasos "
                    + "siguientes; despedida y firma");

    private final String etiqueta;
    private final String estructura;

    TipoDocumento(String etiqueta, String estructura) {
        this.etiqueta = etiqueta;
        this.estructura = estructura;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public String estructura() {
        return estructura;
    }
}
