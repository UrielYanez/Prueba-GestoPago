package com.proyecto.servicios.model;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarritoSeleccionarTodosRequestDto {

    @NotNull(message = "El campo seleccionado es obligatorio.")
    private Boolean seleccionado;
}
