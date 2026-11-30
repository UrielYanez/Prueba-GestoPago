package com.proyecto.servicios.model;

import com.proyecto.servicios.entity.postgres.EstatusCuenta;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * DTO para actualización de cuenta vía @RequestBody (PATCH).
 */
@Getter
@Setter
public class CuentaActualizacionDto {

    @NotBlank(message = "El número de cuenta es obligatorio")
    @Pattern(regexp = "^\\d{10}$", message = "El número de cuenta debe contener exactamente 10 dígitos")
    private String numeroCuenta;

    @PositiveOrZero(message = "El saldo de la cuenta no puede ser negativo")
    private BigDecimal saldo;
    private EstatusCuenta estatus;
}
