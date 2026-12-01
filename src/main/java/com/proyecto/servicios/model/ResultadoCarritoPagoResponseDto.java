package com.proyecto.servicios.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResultadoCarritoPagoResponseDto {

    private String numeroCuenta;
    private int totalSolicitados;
    private int totalExitosos;
    private int totalRechazados;
    private int totalPendientes;
    private BigDecimal montoCobrado;
    private BigDecimal montoReembolsado;
    private BigDecimal nuevoSaldoCuenta;
    private List<ResultadoItemCarritoDto> resultados;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResultadoItemCarritoDto {
        private String idProducto;
        private String nombreProducto;
        private String nombreServicio;
        private int indiceUnidad;
        private BigDecimal monto;
        private String estado;
        private String upc;
        private String numAutorizacion;
        private String pinGiftCard;
        private String mensaje;
        private boolean reembolsado;
        private String leyendaProducto;
    }
}
