package com.tizaia.cuentas;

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
import java.util.UUID;

@Entity
@Table(name = "usuario")
public class Usuario {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, updatable = false, length = 255)
    private String sub;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 254)
    private String correo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "institucion_id")
    private Institucion institucion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCuenta estado = EstadoCuenta.ACTIVA;

    @Column(nullable = false, updatable = false)
    private Instant creado;

    protected Usuario() {
    }

    public Usuario(String sub, String nombre, String correo, Rol rol) {
        this.id = UUID.randomUUID();
        this.sub = sub;
        this.nombre = nombre;
        this.correo = correo;
        this.rol = rol;
        this.creado = Instant.now();
    }

    public void actualizarPerfil(String nombre, Institucion institucion) {
        this.nombre = nombre;
        this.institucion = institucion;
    }

    public void asignarRol(Rol nuevo) {
        this.rol = nuevo;
    }

    public void suspender() {
        this.estado = EstadoCuenta.SUSPENDIDA;
    }

    public void reactivar() {
        this.estado = EstadoCuenta.ACTIVA;
    }

    public boolean estaActiva() {
        return estado == EstadoCuenta.ACTIVA;
    }

    public boolean esAdministrador() {
        return rol == Rol.ADMIN;
    }

    public boolean perfilCompleto() {
        return institucion != null;
    }

    public UUID id() {
        return id;
    }

    public String sub() {
        return sub;
    }

    public String nombre() {
        return nombre;
    }

    public String correo() {
        return correo;
    }

    public String institucion() {
        return institucion == null ? null : institucion.nombre();
    }

    public Rol rol() {
        return rol;
    }

    public EstadoCuenta estado() {
        return estado;
    }

    public Instant creado() {
        return creado;
    }
}
