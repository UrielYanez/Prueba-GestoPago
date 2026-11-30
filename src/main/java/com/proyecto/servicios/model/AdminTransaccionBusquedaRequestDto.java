package com.proyecto.servicios.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class AdminTransaccionBusquedaRequestDto {
    private String correo;
    private String numeroCuenta;
    private String estado;
    private String upc;
    private String idProducto;
    private String busqueda;
    private BigDecimal montoMin;
    private BigDecimal montoMax;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Integer page;
    private Integer size;
}
