package com.tizaia.conversaciones;

import com.tizaia.cifrado.ConvertidorCifrado;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversacion")
public class Conversacion {
    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private UUID usuarioId;

    @Convert(converter = ConvertidorCifrado.class)
    @Column(nullable = false, length = 1000)
    private String titulo;

    @Column(nullable = false, updatable = false)
    private Instant creada;

    @Column(nullable = false)
    private Instant actualizada;

    @Column(nullable = false)
    private boolean archivada;

    @Convert(converter = ConvertidorCifrado.class)
    @Column(length = 200000)
    private String resumen;

    @Column(name = "resumen_hasta", nullable = false)
    private long resumenHasta;

    protected Conversacion() {
    }

    public Conversacion(UUID usuarioId, String titulo) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.titulo = titulo;
        this.creada = Instant.now();
        this.actualizada = this.creada;
    }

    public void registrarActividad() {
        this.actualizada = Instant.now();
    }

    /** Archivar o restaurar no cuenta como actividad: la conversación conserva su lugar cronológico. */
    public void archivar(boolean archivada) {
        this.archivada = archivada;
    }

    public void renombrar(String nuevoTitulo) {
        this.titulo = nuevoTitulo;
    }

    public void actualizarResumen(String resumen, long hastaOrden) {
        this.resumen = resumen;
        this.resumenHasta = hastaOrden;
    }

    public String resumen() {
        return resumen;
    }

    public long resumenHasta() {
        return resumenHasta;
    }

    public boolean archivada() {
        return archivada;
    }

    public UUID id() {
        return id;
    }

    public UUID usuarioId() {
        return usuarioId;
    }

    public String titulo() {
        return titulo;
    }

    public Instant actualizada() {
        return actualizada;
    }
}
