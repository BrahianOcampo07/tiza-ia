package com.tizaia.cuentas;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "institucion")
public class Institucion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 150)
    private String nombre;

    protected Institucion() {
    }

    public Institucion(String nombre) {
        this.nombre = nombre;
    }

    public Long id() {
        return id;
    }

    public String nombre() {
        return nombre;
    }
}
