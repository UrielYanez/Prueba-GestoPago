package com.proyecto.servicios.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminResumenResponseDto {
    private long totalClientes;
    private long clientesActivos;
    private long totalUsuarios;
    private long totalAdmins;
    private long totalCuentas;
    private BigDecimal saldoGlobalCuentas;
    private long totalTransacciones;
    private long transaccionesExitosas;
    private long transaccionesRechazadas;
    private long transaccionesPendientes;
    private long totalProductos;
    private boolean catalogoDisponible;
}
