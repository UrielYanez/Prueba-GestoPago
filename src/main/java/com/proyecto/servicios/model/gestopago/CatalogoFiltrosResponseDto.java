package com.proyecto.servicios.model.gestopago;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogoFiltrosResponseDto {

    private List<CategoriaItem> categorias;
    private List<ProveedorItem> proveedores;
    private List<String> tiposOperacion;
    private Double precioMinimo;
    private Double precioMaximo;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoriaItem {
        private String idCatTipoServicio;
        private String nombre;
        private long total;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProveedorItem {
        private String idServicio;
        private String nombre;
        private long total;
    }
}
