package com.tizaia.conversaciones;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class Contratos {
    private Contratos() {
    }

    /** {@code documento} es el tipo de borrador (RF-05) o nulo en un mensaje corriente. */
    public record MensajeVista(String autor, String contenido, Instant creado, boolean interrumpida, String documento) {
        static MensajeVista de(Mensaje m) {
            return new MensajeVista(m.autor().name(), m.contenido(), m.creado(), m.interrumpida(),
                    m.documento() == null ? null : m.documento().name());
        }
    }

    public record SolicitudDocumento(String tipo, String indicaciones) {
    }

    public record ResumenConversacion(UUID id, String titulo, Instant actualizada) {
    }

    public record DetalleConversacion(UUID id, String titulo, boolean archivada, List<MensajeVista> mensajes,
            OcupacionContexto contexto) {
    }

    /** Estado de la ventana de contexto de una conversación. Los tokens son estimaciones; el umbral es un porcentaje. */
    public record OcupacionContexto(int porcentaje, boolean resumida, long tokensUsados, long tokensTotales,
            long tokensInstrucciones, long tokensResumen, long tokensMensajes, long mensajesCompletos,
            long mensajesResumidos, int umbralResumen) {
    }

    /** Nuevo nombre de una conversación (lo escribe la persona; se valida en el servidor). */
    public record SolicitudTitulo(String titulo) {
    }

    public record SolicitudMensaje(String texto) {
    }

    public record RespuestaMensaje(UUID idConversacion, MensajeVista respuesta) {
    }
}
