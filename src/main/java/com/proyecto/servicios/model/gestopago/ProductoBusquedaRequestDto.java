package com.proyecto.servicios.model.gestopago;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Petición de búsqueda, filtrado avanzado y paginación del catálogo de productos")
public class ProductoBusquedaRequestDto {

    @Schema(description = "Texto de búsqueda por nombre de producto o compañía", example = "Telcel")
    private String busqueda;

    @Schema(description = "Filtro por categoría", example = "1")
    private String idCatTipoServicio;

    @Schema(description = "Filtro por identificador de servicio o compañía", example = "1")
    private String idServicio;

    @Schema(description = "Filtro por tipo de operación: RECARGA, GIFTCARD, PAGO_SERVICIO", example = "RECARGA")
    private String tipoOperacion;

    @Schema(description = "Filtro por nombre exacto del proveedor o compañía", example = "Telcel")
    private String proveedor;

    @Schema(description = "Precio mínimo", example = "20")
    private Double precioMin;

    @Schema(description = "Precio máximo", example = "500")
    private Double precioMax;

    @Schema(description = "Filtrar únicamente productos de monto abierto", example = "false")
    private Boolean soloMontoAbierto;

    @Schema(description = "Incluir productos inactivos (uso administrativo)", example = "false")
    private Boolean incluirInactivos;

    @Schema(description = "Filtro administrativo por estado del producto: TODOS, ACTIVE, INACTIVE", example = "ACTIVE")
    private String estado;

    @Schema(description = "Criterio de ordenamiento: NOMBRE_ASC, PRECIO_ASC, PRECIO_DESC, PROVEEDOR_ASC", example = "NOMBRE_ASC")
    private String ordenarPor;

    @Schema(description = "Número de página (base 0)", example = "0")
    private Integer page;

    @Schema(description = "Tamaño de página", example = "20")
    private Integer size;
}
