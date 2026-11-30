package com.proyecto.servicios.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ItemCarritoPagoDto {

    @NotBlank(message = "El idServicio es obligatorio")
    private String idServicio;

    @NotBlank(message = "El idProducto es obligatorio")
    private String idProducto;

    @NotNull(message = "El precio es obligatorio")
    @Positive(message = "El precio debe ser mayor a cero")
    private BigDecimal precio;

    @Pattern(regexp = "^$|.*\\S.*", message = "El distribuidor no puede contener únicamente espacios")
    private String distribuidor;

    @NotNull(message = "La bandera de tipo de operación es obligatoria")
    private Boolean bandera;

    private String telefono;

    private String referencia;

    @Min(value = 1, message = "La cantidad mínima por producto es 1")
    @Max(value = 10, message = "La cantidad máxima por producto es 10")
    @Builder.Default
    private Integer cantidad = 1;

    private String idOperacionCliente;
}
