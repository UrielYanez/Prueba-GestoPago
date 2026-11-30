package com.proyecto.servicios.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarritoResponseDto {
    private List<CarritoItemResponseDto> items;
    private int totalItemsCount;
    private int totalUnitsCount;
    private int selectedUnitsCount;
    private BigDecimal selectedTotal;
}
