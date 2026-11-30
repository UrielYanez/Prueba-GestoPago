package com.proyecto.servicios.model;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepositoCuentaResponseDto {
    private Long id;
    private String folio;
    private String numeroCuenta;
    private BigDecimal monto;
    private BigDecimal saldoAnterior;
    private BigDecimal saldoNuevo;
    private String concepto;
    private String realizadoPor;
    private String origen;
    private LocalDateTime fechaDeposito;
    private String nombreTitular;
    private String correoTitular;
}
