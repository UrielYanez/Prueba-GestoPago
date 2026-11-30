package com.proyecto.servicios.model;

import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CarritoItemResponseDto {
    private CatProductJsonDto product;
    private Integer quantity;
    private Boolean selected;
    private String montoVariable;
}
