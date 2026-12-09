package com.tizaia.auditoria;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Un hecho auditado. Es inmutable: solo se crea (no hay métodos de modificación). */
@Entity
@Table(name = "auditoria")
public class RegistroAuditoria {
    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private Instant momento;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "actor_correo", length = 254, updatable = false)
    private String actorCorreo;

    @Column(nullable = false, length = 40, updatable = false)
    private String accion;

    @Column(nullable = false, length = 20, updatable = false)
    private String entidad;

    @Column(name = "objetivo_id", length = 64, updatable = false)
    private String objetivoId;

    @Column(length = 200, updatable = false)
    private String objetivo;

    @Column(length = 300, updatable = false)
    private String detalle;

    @Column(nullable = false, length = 10, updatable = false)
    private String resultado;

    protected RegistroAuditoria() {
    }

    RegistroAuditoria(UUID actorId, String actorCorreo, String accion, String entidad, String objetivoId, String objetivo,
                      String detalle, String resultado) {
        this.id = UUID.randomUUID();
        this.momento = Instant.now();
        this.actorId = actorId;
        this.actorCorreo = recortar(actorCorreo, 254);
        this.accion = accion;
        this.entidad = entidad;
        this.objetivoId = recortar(objetivoId, 64);
        this.objetivo = recortar(objetivo, 200);
        this.detalle = recortar(detalle, 300);
        this.resultado = resultado;
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.replaceAll("[\\p{Cntrl}]", " ").strip();
        return limpio.length() <= maximo ? limpio : limpio.substring(0, maximo);
    }

    public UUID id() { return id; }
    public Instant momento() { return momento; }
    public UUID actorId() { return actorId; }
    public String actorCorreo() { return actorCorreo; }
    public String accion() { return accion; }
    public String entidad() { return entidad; }
    public String objetivoId() { return objetivoId; }
    public String objetivo() { return objetivo; }
    public String detalle() { return detalle; }
    public String resultado() { return resultado; }
}
