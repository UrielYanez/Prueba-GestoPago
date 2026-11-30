package com.proyecto.servicios.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarritoAgregarRequestDto {

    @NotBlank(message = "El idProducto es obligatorio.")
    private String idProducto;

    @Min(value = 1, message = "La cantidad mínima es 1.")
    @Max(value = 10, message = "La cantidad máxima por producto es 10.")
    private Integer cantidad;
}
