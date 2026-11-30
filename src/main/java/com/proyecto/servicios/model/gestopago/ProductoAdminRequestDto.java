package com.proyecto.servicios.model.gestopago;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductoAdminRequestDto {

    @NotBlank(message = "El idProducto es obligatorio")
    private String idProducto;

    @NotBlank(message = "El idServicio es obligatorio")
    private String idServicio;

    @NotBlank(message = "El nombre del servicio o proveedor es obligatorio")
    private String servicio;

    @NotBlank(message = "El nombre del producto es obligatorio")
    private String producto;

    @PositiveOrZero(message = "El precio no puede ser negativo")
    private Double precio;

    @NotBlank(message = "El idCatTipoServicio es obligatorio")
    private String idCatTipoServicio;

    @Pattern(regexp = "^$|.*\\S.*", message = "El tipoFront no puede contener únicamente espacios en blanco")
    private String tipoFront;
    private Boolean hasDigitoVerificador;
    private Boolean showAyuda;
    @Pattern(regexp = "^$|.*\\S.*", message = "El tipoReferencia no puede contener únicamente espacios en blanco")
    private String tipoReferencia;
    @Pattern(regexp = "^$|.*\\S.*", message = "La leyenda no puede contener únicamente espacios en blanco")
    private String legend;
    private ProductStatusEnum status;
}
