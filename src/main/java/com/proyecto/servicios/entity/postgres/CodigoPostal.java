package com.proyecto.servicios.entity.postgres;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "codigos_postales")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodigoPostal {

    @Id
    @Column(name = "cp", length = 5, nullable = false)
    private String cp;

    @Column(name = "estado", length = 120, nullable = false)
    private String estado;

    @Column(name = "municipio", length = 120, nullable = false)
    private String municipio;

    @Column(name = "ciudad", length = 120)
    private String ciudad;

    @Column(name = "colonias", columnDefinition = "TEXT", nullable = false)
    private String colonias;
}
