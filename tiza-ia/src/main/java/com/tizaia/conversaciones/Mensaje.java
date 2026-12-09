package com.tizaia.conversaciones;

import com.tizaia.cifrado.ConvertidorCifrado;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mensaje")
public class Mensaje {
    @Id
    private UUID id;

    @Column(name = "conversacion_id", nullable = false, updatable = false)
    private UUID conversacionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private AutorMensaje autor;

    @Convert(converter = ConvertidorCifrado.class)
    @Column(nullable = false, updatable = false, length = 200000)
    private String contenido;

    @Column(nullable = false, updatable = false)
    private Instant creado;

    @Column(nullable = false, updatable = false)
    private boolean interrumpida;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", updatable = false, length = 20)
    private TipoDocumento documento;

    @Column(name = "orden", insertable = false, updatable = false)
    private Long orden;

    protected Mensaje() {
    }

    public Mensaje(UUID conversacionId, AutorMensaje autor, String contenido) {
        this(conversacionId, autor, contenido, false);
    }

    public Mensaje(UUID conversacionId, AutorMensaje autor, String contenido, boolean interrumpida) {
        this.interrumpida = interrumpida;
        this.id = UUID.randomUUID();
        this.conversacionId = conversacionId;
        this.autor = autor;
        this.contenido = contenido;
        this.creado = Instant.now();
    }

    public Mensaje(UUID conversacionId, AutorMensaje autor, String contenido, boolean interrumpida, TipoDocumento documento) {
        this(conversacionId, autor, contenido, interrumpida);
        this.documento = documento;
    }

    public TipoDocumento documento() {
        return documento;
    }

    public Long orden() {
        return orden;
    }

    public AutorMensaje autor() {
        return autor;
    }

    public String contenido() {
        return contenido;
    }

    public boolean interrumpida() {
        return interrumpida;
    }

    public Instant creado() {
        return creado;
    }
}
