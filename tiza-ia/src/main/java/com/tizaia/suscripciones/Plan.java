package com.tizaia.suscripciones;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "plan")
public class Plan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String nombre;

    @Column(nullable = false, length = 300)
    private String descripcion;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precio;

    @Column(nullable = false, length = 3)
    private String moneda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Periodicidad periodicidad;

    @Column(name = "limite_consultas", nullable = false)
    private int limiteConsultas;

    @Column(name = "limite_tokens", nullable = false)
    private long limiteTokens;

    @Column(name = "genera_documentos", nullable = false)
    private boolean generaDocumentos;

    @Column(nullable = false)
    private boolean activo = true;

    @Column
    private Boolean predeterminado;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_beneficio", joinColumns = @JoinColumn(name = "plan_id"))
    @OrderColumn(name = "orden")
    @Column(name = "texto", nullable = false, length = 120)
    private List<String> beneficios = new ArrayList<>();

    protected Plan() {
    }

    public static final long TOKENS_POR_CONSULTA = 4000;

    public Plan(String nombre, String descripcion, BigDecimal precio, String moneda, Periodicidad periodicidad,
                int limiteConsultas, List<String> beneficios) {
        this(nombre, descripcion, precio, moneda, periodicidad, limiteConsultas, limiteConsultas * TOKENS_POR_CONSULTA, beneficios);
    }

    public Plan(String nombre, String descripcion, BigDecimal precio, String moneda, Periodicidad periodicidad,
                int limiteConsultas, long limiteTokens, List<String> beneficios) {
        actualizar(nombre, descripcion, precio, moneda, periodicidad, limiteConsultas, limiteTokens, beneficios);
    }

    public void actualizar(String nombre, String descripcion, BigDecimal precio, String moneda,
                           Periodicidad periodicidad, int limiteConsultas, long limiteTokens, List<String> beneficios) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.precio = precio;
        this.moneda = moneda;
        this.periodicidad = periodicidad;
        this.limiteConsultas = limiteConsultas;
        this.limiteTokens = limiteTokens;
        this.beneficios.clear();
        this.beneficios.addAll(beneficios);
    }

    public void fijarGeneraDocumentos(boolean generaDocumentos) {
        this.generaDocumentos = generaDocumentos;
    }

    public boolean generaDocumentos() {
        return generaDocumentos;
    }

    public void fijarActivo(boolean activo) {
        this.activo = activo;
    }

    public boolean esGratuito() {
        return precio.signum() == 0;
    }

    public boolean esPredeterminado() {
        return Boolean.TRUE.equals(predeterminado);
    }

    public Long id() {
        return id;
    }

    public String nombre() {
        return nombre;
    }

    public String descripcion() {
        return descripcion;
    }

    public BigDecimal precio() {
        return precio;
    }

    public String moneda() {
        return moneda;
    }

    public Periodicidad periodicidad() {
        return periodicidad;
    }

    public int limiteConsultas() {
        return limiteConsultas;
    }

    public long limiteTokens() {
        return limiteTokens;
    }

    public boolean activo() {
        return activo;
    }

    public List<String> beneficios() {
        return List.copyOf(beneficios);
    }
}
