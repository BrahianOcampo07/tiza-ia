package com.tizaia.tokens;

import com.tizaia.api.Validaciones;
import com.tizaia.ia.RespuestaIa;
import com.tizaia.ia.Turno;
import com.tizaia.tokens.RepositorioMovimientosTokens.SumaTipo;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cupo comercial de tokens y libro de movimientos. Solo el servidor contabiliza: las cifras salen de las métricas
 * que informa el proveedor de IA (si no las informa, se estima y el movimiento queda marcado).
 *
 * <p>Para no superar el cupo con peticiones simultáneas, la admisión (que bloquea la fila del usuario) aparta una
 * RESERVA; al terminar la consulta la reserva se convierte en CONSUMO con las cifras reales, y si la consulta falla
 * se borra. Convertir una reserva dos veces no tiene efecto, de modo que nunca se cuenta dos veces.
 */
@Service
public class ServicioTokens {
    public static final long ASIGNACION_MAXIMA = 10_000_000L;
    static final Set<TipoMovimiento> CONSUMOS = EnumSet.of(TipoMovimiento.CONSUMO, TipoMovimiento.RESUMEN);

    private final RepositorioMovimientosTokens movimientos;
    private final PropiedadesTokens propiedades;

    public ServicioTokens(RepositorioMovimientosTokens movimientos, PropiedadesTokens propiedades) {
        this.movimientos = movimientos;
        this.propiedades = propiedades;
    }

    public record Cupo(long limitePlan, long extra, long entrada, long salida, long reservado, Instant renovacion) {
        public long limite() {
            return limitePlan + extra;
        }

        public long consumido() {
            return entrada + salida;
        }

        public long disponible() {
            return Math.max(0, limite() - consumido() - reservado);
        }

        public long saldo() {
            return Math.max(0, limite() - consumido());
        }

        public int porcentaje() {
            return limite() <= 0 ? 100 : (int) Math.min(100, consumido() * 100 / limite());
        }

        public boolean agotado() {
            return consumido() >= limite();
        }

        public int nivelAviso() {
            long c = consumido() * 100;
            if (c >= 100 * limite()) {
                return 100;
            }
            if (c >= 95 * limite()) {
                return 95;
            }
            return c >= 80 * limite() ? 80 : 0;
        }
    }

    public Cupo cupo(UUID usuarioId, Instant inicioCiclo, Instant renovacion, long limitePlan, Instant ahora) {
        long entrada = 0;
        long salida = 0;
        long extra = 0;
        for (SumaTipo s : movimientos.sumarPorTipo(usuarioId, inicioCiclo)) {
            if (s.getTipo().esConsumo()) {
                entrada += s.getEntrada();
                salida += s.getSalida();
            } else if (s.getTipo() == TipoMovimiento.ASIGNACION) {
                extra += s.getTotal();
            }
        }
        long reservado = movimientos.sumarReservasVigentes(usuarioId, TipoMovimiento.RESERVA,
                ahora.minus(propiedades.vigenciaReserva()));
        return new Cupo(limitePlan, extra, entrada, salida, reservado, renovacion);
    }

    @Transactional
    public UUID reservar(UUID usuarioId, long disponible) {
        long cantidad = Math.max(1, Math.min(disponible, propiedades.reservaPorConsulta()));
        return movimientos.save(MovimientoTokens.reserva(usuarioId, cantidad)).id();
    }

    /** Cierra una consulta con las cifras reales. Idempotente: una reserva ya liquidada no se vuelve a contar. */
    @Transactional
    public void liquidar(UUID reservaId, UUID usuarioId, UUID conversacionId, RespuestaIa respuesta, List<Turno> enviados,
                         String instruccion) {
        Medida m = medir(respuesta, enviados, instruccion);
        Optional<MovimientoTokens> reserva = movimientos.findById(reservaId);
        if (reserva.isPresent()) {
            if (reserva.get().liquidar(conversacionId, m.entrada(), m.salida(), m.estimado(), m.modelo())) {
                movimientos.save(reserva.get());
            }
            return;
        }
        movimientos.save(MovimientoTokens.gasto(usuarioId, conversacionId, TipoMovimiento.CONSUMO, m.entrada(), m.salida(),
                m.estimado(), m.modelo()));
    }

    @Transactional
    public void liberar(UUID reservaId) {
        movimientos.findById(reservaId).filter(r -> r.tipo() == TipoMovimiento.RESERVA).ifPresent(movimientos::delete);
    }

    @Transactional
    public void registrarResumen(UUID usuarioId, UUID conversacionId, RespuestaIa respuesta, List<Turno> enviados,
                                 String instruccion) {
        Medida m = medir(respuesta, enviados, instruccion);
        movimientos.save(MovimientoTokens.gasto(usuarioId, conversacionId, TipoMovimiento.RESUMEN, m.entrada(), m.salida(),
                m.estimado(), m.modelo()));
    }

    @Transactional
    public MovimientoTokens asignar(UUID usuarioId, UUID adminId, Long tokens, String nota) {
        if (tokens == null || tokens < 1 || tokens > ASIGNACION_MAXIMA) {
            throw Validaciones.invalido("TOKENS_INVALIDOS", "Indica una cantidad de tokens entre 1 y " + ASIGNACION_MAXIMA + ".");
        }
        String notaLimpia = nota == null ? null : Validaciones.limpiar(nota);
        if (notaLimpia != null && !notaLimpia.isEmpty()) {
            if (notaLimpia.length() > 200) {
                throw Validaciones.invalido("NOTA_INVALIDA", "La nota admite hasta 200 caracteres.");
            }
            Validaciones.textoLibre(notaLimpia, "NOTA_INVALIDA", "La nota no es válida.");
        } else {
            notaLimpia = null;
        }
        return movimientos.save(MovimientoTokens.asignacion(usuarioId, adminId, tokens, notaLimpia));
    }

    public List<MovimientoTokens> historialDe(UUID usuarioId, int limite) {
        return movimientos.findByUsuarioIdAndTipoNotOrderByCreadoDesc(usuarioId, TipoMovimiento.RESERVA, PageRequest.of(0, limite));
    }

    public List<MovimientoTokens> historialGlobal(int limite) {
        return movimientos.findByTipoNotOrderByCreadoDesc(TipoMovimiento.RESERVA, PageRequest.of(0, limite));
    }

    @Transactional
    public void borrarDe(UUID usuarioId) {
        movimientos.deleteByUsuarioId(usuarioId);
    }

    public RepositorioMovimientosTokens.Totales totalesDesde(Instant desde) {
        return movimientos.totales(CONSUMOS, desde);
    }

    public List<RepositorioMovimientosTokens.SumaDia> porDia(Instant desde) {
        return movimientos.sumarPorDia(CONSUMOS, desde);
    }

    public List<RepositorioMovimientosTokens.SumaUsuario> topUsuarios(Instant desde, int cuantos) {
        return movimientos.sumarPorUsuario(CONSUMOS, desde, PageRequest.of(0, cuantos));
    }

    public PropiedadesTokens propiedades() {
        return propiedades;
    }

    private record Medida(long entrada, long salida, boolean estimado, String modelo) {
    }

    private static Medida medir(RespuestaIa r, List<Turno> enviados, String instruccion) {
        if (r.tieneMetricas()) {
            return new Medida(r.tokensEntrada(), r.tokensSalida(), false, r.modelo());
        }
        long entrada = Tokens.estimar(instruccion) + Tokens.estimar(enviados);
        return new Medida(entrada, Tokens.estimar(r.texto()), true, r.modelo());
    }
}
