package com.tizaia.administracion;

import com.tizaia.cuentas.EstadoCuenta;
import com.tizaia.cuentas.Rol;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Contratos JSON de la administración (RNF-05). Nunca incluyen el contenido de conversaciones ni archivos (D10). */
public final class Contratos {
    private Contratos() {
    }

    public record UsuarioAdmin(UUID id, String nombre, String correo, String institucion, Rol rol, EstadoCuenta estado,
                               String plan, String estadoSuscripcion, Instant creado) {
    }

    public record DetalleUsuarioAdmin(UsuarioAdmin usuario, UUID suscripcionId, Instant inicioSuscripcion,
                                      Instant vencimientoSuscripcion, long consultasEnElCiclo, Integer limiteDeConsultas) {
    }

    public record SolicitudEdicion(String nombre, String institucion) {
    }

    public record PlanConUsuarios(String plan, long usuarios) {
    }

    /** Indicadores calculados a partir de los datos existentes (sin cifras decorativas). */
    public record Indicadores(long usuariosTotales, long usuariosActivos, long usuariosSuspendidos,
                              long suscripcionesActivas, long suscripcionesVencidas, long solicitudesPendientes,
                              List<PlanConUsuarios> usuariosPorPlan, List<UsuarioAdmin> registrosRecientes) {
    }
}
