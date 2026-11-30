package com.proyecto.servicios.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarritoActualizarItemRequestDto {

    @NotBlank(message = "El idProducto es obligatorio.")
    private String idProducto;

    @Min(value = 0, message = "La cantidad no puede ser negativa.")
    @Max(value = 10, message = "La cantidad máxima por producto es 10.")
    private Integer cantidad;

    private Boolean seleccionado;

    @Size(max = 30, message = "El monto variable excede la longitud permitida.")
    private String montoVariable;
}
