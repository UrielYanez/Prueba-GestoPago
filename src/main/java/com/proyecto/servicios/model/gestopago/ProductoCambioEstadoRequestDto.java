package com.proyecto.servicios.model.gestopago;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductoCambioEstadoRequestDto {

    @NotEmpty(message = "Debes seleccionar al menos un producto.")
    private List<String> idsProducto;

    @NotNull(message = "El estado destino (ACTIVE o INACTIVE) es obligatorio.")
    private ProductStatusEnum status;
}
