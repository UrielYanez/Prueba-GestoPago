package com.proyecto.servicios.model;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HistorialDepositosRequestDto {
    private String numeroCuenta;
    private BigDecimal montoMin;
    private BigDecimal montoMax;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private String busqueda;
    private String ordenarPor;
    private Integer page;
    private Integer size;
}
