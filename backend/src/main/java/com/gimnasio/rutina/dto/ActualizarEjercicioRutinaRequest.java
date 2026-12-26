package com.gimnasio.rutina.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public class ActualizarEjercicioRutinaRequest {
    @JsonProperty @Positive private Integer posicion;
    @JsonProperty @Positive private Integer series;
    @JsonProperty @Positive private Integer repeticiones;
    @PositiveOrZero private BigDecimal pesoKg;
    @PositiveOrZero private Integer descansoSegundos;
    @Size(max = 500) private String notas;

    // Jackson solo llama a los setters para claves presentes, incluso si valen null.
    private boolean incluyePesoKg;
    private boolean incluyeDescansoSegundos;
    private boolean incluyeNotas;

    @JsonSetter
    public void setPesoKg(BigDecimal pesoKg) {
        incluyePesoKg = true;
        this.pesoKg = pesoKg;
    }

    @JsonSetter
    public void setDescansoSegundos(Integer descansoSegundos) {
        incluyeDescansoSegundos = true;
        this.descansoSegundos = descansoSegundos;
    }

    @JsonSetter
    public void setNotas(String notas) {
        incluyeNotas = true;
        this.notas = notas;
    }

    public Integer posicion() { return posicion; }
    public Integer series() { return series; }
    public Integer repeticiones() { return repeticiones; }
    public BigDecimal pesoKg() { return pesoKg; }
    public Integer descansoSegundos() { return descansoSegundos; }
    public String notas() { return notas; }
    public boolean incluyePesoKg() { return incluyePesoKg; }
    public boolean incluyeDescansoSegundos() { return incluyeDescansoSegundos; }
    public boolean incluyeNotas() { return incluyeNotas; }
}
