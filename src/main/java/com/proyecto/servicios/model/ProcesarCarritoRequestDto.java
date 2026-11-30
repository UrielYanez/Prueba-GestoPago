package com.proyecto.servicios.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcesarCarritoRequestDto {

    @NotBlank(message = "El número de cuenta es obligatorio")
    @Pattern(regexp = "^\\d{10}$", message = "El número de cuenta debe contener exactamente 10 dígitos")
    private String numeroCuenta;

    @NotBlank(message = "El PIN de confirmación es obligatorio")
    @Pattern(regexp = "^\\d{6}$", message = "El PIN de confirmación debe contener exactamente 6 dígitos")
    private String pin;

    @NotEmpty(message = "El carrito debe contener al menos un producto seleccionado")
    @Size(max = 20, message = "Máximo 20 productos distintos por lote")
    @Valid
    private List<ItemCarritoPagoDto> items;
}
