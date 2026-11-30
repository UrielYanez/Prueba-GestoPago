package com.proyecto.servicios.model;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HistorialDepositosResponseDto {
    private PaginatedResponse<DepositoCuentaResponseDto> pagina;
    private BigDecimal totalDepositado;
    private long totalOperaciones;
    private BigDecimal promedioDeposito;
}
