package com.gimnasio.ejercicio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ejercicios")
public class Ejercicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(name = "medio_url", length = 500)
    private String medioUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "medio_tipo", length = 20)
    private MedioTipo medioTipo;

    @Column(name = "usuario_id")
    private Long usuarioId;

    protected Ejercicio() {
    }

    public Ejercicio(String nombre, String medioUrl, MedioTipo medioTipo, Long usuarioId) {
        this.nombre = nombre;
        this.medioUrl = medioUrl;
        this.medioTipo = medioTipo;
        this.usuarioId = usuarioId;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getMedioUrl() {
        return medioUrl;
    }

    public MedioTipo getMedioTipo() {
        return medioTipo;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }
}
