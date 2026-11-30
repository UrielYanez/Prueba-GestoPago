package com.proyecto.servicios.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class DepositoCuentaRequestDto {

    @NotBlank(message = "El número de cuenta es obligatorio")
    @Pattern(regexp = "^\\d{10}$", message = "El número de cuenta debe contener exactamente 10 dígitos")
    private String numeroCuenta;

    @NotNull(message = "El monto a depositar es obligatorio")
    @DecimalMin(value = "1.00", message = "El monto mínimo de depósito es $1.00 MXN")
    @DecimalMax(value = "50000.00", message = "El monto máximo por depósito es $50,000.00 MXN")
    private BigDecimal monto;

    @Size(max = 120, message = "El concepto no puede exceder los 120 caracteres")
    @Pattern(regexp = "^$|.*\\S.*", message = "El concepto no puede contener únicamente espacios en blanco")
    private String concepto;
}
