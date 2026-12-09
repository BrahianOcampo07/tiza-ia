package com.tizaia.suscripciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;

@Entity
@Table(name = "suscripcion")
public class Suscripcion {
    public static final String VENCIDA = "VENCIDA";

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private UUID usuarioId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoSuscripcion estado;

    @Column(nullable = false)
    private Instant inicio;

    @Column
    private Instant vencimiento;

    @Column(nullable = false, updatable = false)
    private Instant creada;

    @Column(name = "clave_vigencia", length = 60)
    private String claveVigencia;

    protected Suscripcion() {
    }

    private Suscripcion(UUID usuarioId, Plan plan, EstadoSuscripcion estado, Instant ahora) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.plan = plan;
        this.estado = estado;
        this.inicio = ahora;
        this.creada = ahora;
        sincronizarClave();
    }

    public static Suscripcion activa(UUID usuarioId, Plan plan, Instant ahora) {
        Suscripcion s = new Suscripcion(usuarioId, plan, EstadoSuscripcion.ACTIVA, ahora);
        s.vencimiento = calcularVencimiento(plan, ahora);
        return s;
    }

    public static Suscripcion pendiente(UUID usuarioId, Plan plan, Instant ahora) {
        return new Suscripcion(usuarioId, plan, EstadoSuscripcion.PENDIENTE, ahora);
    }

    public void activar(Instant ahora) {
        this.estado = EstadoSuscripcion.ACTIVA;
        this.inicio = ahora;
        this.vencimiento = calcularVencimiento(plan, ahora);
        sincronizarClave();
    }

    public void cancelar() {
        this.estado = EstadoSuscripcion.CANCELADA;
        sincronizarClave();
    }

    public void renovar(Instant ahora) {
        if (vencimiento != null && vencimiento.isAfter(ahora)) {
            this.vencimiento = sumarPeriodo(plan, vencimiento);
        } else {
            this.inicio = ahora;
            this.vencimiento = calcularVencimiento(plan, ahora);
        }
    }

    public boolean estaVencida(Instant ahora) {
        return estado == EstadoSuscripcion.ACTIVA && vencimiento != null && !vencimiento.isAfter(ahora);
    }

    public String estadoVisible(Instant ahora) {
        return estaVencida(ahora) ? VENCIDA : estado.name();
    }

    public Instant inicioDelCiclo(Instant ahora) {
        ZonedDateTime desde = inicio.atZone(ZoneOffset.UTC);
        long completos = plan.periodicidad().unidad().between(desde, ahora.atZone(ZoneOffset.UTC));
        return desde.plus(Math.max(0, completos), plan.periodicidad().unidad()).toInstant();
    }

    public Instant finDelCiclo(Instant ahora) {
        return sumarPeriodo(plan, inicioDelCiclo(ahora));
    }

    private static Instant calcularVencimiento(Plan plan, Instant desde) {
        return plan.esGratuito() ? null : sumarPeriodo(plan, desde);
    }

    private static Instant sumarPeriodo(Plan plan, Instant desde) {
        return desde.atZone(ZoneOffset.UTC).plus(1, plan.periodicidad().unidad()).toInstant();
    }

    private void sincronizarClave() {
        this.claveVigencia = estado == EstadoSuscripcion.CANCELADA ? null : usuarioId + ":" + estado.name();
    }

    public UUID id() {
        return id;
    }

    public UUID usuarioId() {
        return usuarioId;
    }

    public Plan plan() {
        return plan;
    }

    public EstadoSuscripcion estado() {
        return estado;
    }

    public Instant inicio() {
        return inicio;
    }

    public Instant vencimiento() {
        return vencimiento;
    }

    public Instant creada() {
        return creada;
    }
}
