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
    private long clientesInactivos;
    private long totalUsuarios;
    private long usuariosActivos;
    private long usuariosBloqueados;
    private long sesionesActivas;
    private long totalAdmins;
    private long totalCuentas;
    private long cuentasActivas;
    private long cuentasBloqueadas;
    private long cuentasInactivas;
    private BigDecimal saldoGlobalCuentas;
    private long totalTransacciones;
    private long transaccionesExitosas;
    private long transaccionesRechazadas;
    private long transaccionesPendientes;
    private BigDecimal montoTotalTransaccionesExitosas;
    private long totalDepositos;
    private BigDecimal montoTotalDepositos;
    private long totalProductos;
    private long productosActivos;
    private long productosInactivos;
    private boolean catalogoDisponible;
}
