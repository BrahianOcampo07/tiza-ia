package com.tizaia.tokens;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Una línea del libro de tokens de un usuario. Nunca guarda el contenido de las conversaciones. */
@Entity
@Table(name = "movimiento_tokens")
public class MovimientoTokens {
    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private UUID usuarioId;

    @Column(name = "conversacion_id")
    private UUID conversacionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMovimiento tipo;

    @Column(nullable = false)
    private long entrada;

    @Column(nullable = false)
    private long salida;

    @Column(nullable = false)
    private long total;

    @Column(nullable = false)
    private boolean estimado;

    @Column(length = 80)
    private String modelo;

    @Column(length = 200)
    private String nota;

    @Column(name = "admin_id", updatable = false)
    private UUID adminId;

    @Column(nullable = false, updatable = false)
    private Instant creado;

    protected MovimientoTokens() {
    }

    private MovimientoTokens(UUID usuarioId, TipoMovimiento tipo, long total) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.tipo = tipo;
        this.total = total;
        this.creado = Instant.now();
    }

    public static MovimientoTokens reserva(UUID usuarioId, long tokens) {
        return new MovimientoTokens(usuarioId, TipoMovimiento.RESERVA, tokens);
    }

    public static MovimientoTokens gasto(UUID usuarioId, UUID conversacionId, TipoMovimiento tipo, long entrada, long salida,
                                         boolean estimado, String modelo) {
        MovimientoTokens m = new MovimientoTokens(usuarioId, tipo, entrada + salida);
        m.conversacionId = conversacionId;
        m.entrada = entrada;
        m.salida = salida;
        m.estimado = estimado;
        m.modelo = limitar(modelo, 80);
        return m;
    }

    public static MovimientoTokens asignacion(UUID usuarioId, UUID adminId, long tokens, String nota) {
        MovimientoTokens m = new MovimientoTokens(usuarioId, TipoMovimiento.ASIGNACION, tokens);
        m.adminId = adminId;
        m.nota = limitar(nota, 200);
        return m;
    }

    /** Convierte una reserva en el consumo real. Solo tiene efecto sobre una RESERVA (así no se cuenta dos veces). */
    public boolean liquidar(UUID conversacionId, long entrada, long salida, boolean estimado, String modelo) {
        if (tipo != TipoMovimiento.RESERVA) {
            return false;
        }
        this.tipo = TipoMovimiento.CONSUMO;
        this.conversacionId = conversacionId;
        this.entrada = entrada;
        this.salida = salida;
        this.total = entrada + salida;
        this.estimado = estimado;
        this.modelo = limitar(modelo, 80);
        return true;
    }

    private static String limitar(String texto, int maximo) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    public UUID id() {
        return id;
    }

    public UUID usuarioId() {
        return usuarioId;
    }

    public UUID conversacionId() {
        return conversacionId;
    }

    public TipoMovimiento tipo() {
        return tipo;
    }

    public long entrada() {
        return entrada;
    }

    public long salida() {
        return salida;
    }

    public long total() {
        return total;
    }

    public boolean estimado() {
        return estimado;
    }

    public String modelo() {
        return modelo;
    }

    public String nota() {
        return nota;
    }

    public UUID adminId() {
        return adminId;
    }

    public Instant creado() {
        return creado;
    }
}
