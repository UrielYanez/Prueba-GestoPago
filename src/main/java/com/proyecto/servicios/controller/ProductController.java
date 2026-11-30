package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.ApiResponse;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatalogoFiltrosResponseDto;
import com.proyecto.servicios.model.gestopago.ProductQueryRequest;
import com.proyecto.servicios.model.gestopago.ProductoBusquedaRequestDto;
import com.proyecto.servicios.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Productos / GestoPago", description = "Consulta y sincronización de catálogos con la API externa de GestoPago")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/getProductList")
    @Operation(summary = "Obtener lista de productos", description = "Consulta los productos almacenados con su ficha técnica completa.")
    public ResponseEntity<ApiResponse<List<CatProductJsonDto>>> getProductListEndpoint() {
        List<CatProductJsonDto> productos = productService.getProductListFromMongo();
        ApiResponse<List<CatProductJsonDto>> respuesta = ApiResponse.exitoso(
                "Productos obtenidos exitosamente.",
                productos,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/productos/buscar")
    @Operation(summary = "Buscar productos con paginación y filtros", description = "Permite buscar productos por nombre/compañía, filtrar por categoría o servicio y paginar los resultados.")
    public ResponseEntity<ApiResponse<PaginatedResponse<CatProductJsonDto>>> buscarProductos(
            @RequestBody(required = false) ProductoBusquedaRequestDto request) {
        PaginatedResponse<CatProductJsonDto> resultado = productService.buscarProductosPaginado(request);
        ApiResponse<PaginatedResponse<CatProductJsonDto>> respuesta = ApiResponse.exitoso(
                "Catálogo consultado exitosamente.",
                resultado,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @GetMapping("/productos/filtros")
    @Operation(summary = "Obtener facetas disponibles para filtrar el catálogo", description = "Devuelve categorías, proveedores, tipos de operación y rango de precios disponibles.")
    public ResponseEntity<ApiResponse<CatalogoFiltrosResponseDto>> obtenerFiltros() {
        CatalogoFiltrosResponseDto filtros = productService.obtenerFiltrosCatalogo();
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Filtros del catálogo obtenidos exitosamente.",
                filtros,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/productos/filtros")
    @Operation(summary = "Obtener facetas filtradas en cascada", description = "Devuelve categorías, proveedores y rango de precios disponibles según la selección activa.")
    public ResponseEntity<ApiResponse<CatalogoFiltrosResponseDto>> obtenerFiltrosCascada(
            @RequestBody(required = false) ProductoBusquedaRequestDto filtro) {
        CatalogoFiltrosResponseDto filtros = productService.obtenerFiltrosCatalogo(filtro);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Filtros del catálogo obtenidos exitosamente.",
                filtros,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/productos/sincronizar")
    @Operation(summary = "Sincronizar catálogo", description = "Descarga y actualiza el catálogo de productos con su ficha técnica completa.")
    public ResponseEntity<ApiResponse<List<CatProductJsonDto>>> sincronizarProductos() {
        productService.syncProductsToMongo();
        List<CatProductJsonDto> productos = productService.getProductListFromMongo();
        ApiResponse<List<CatProductJsonDto>> respuesta = ApiResponse.exitoso(
                "Sincronización completada exitosamente. Total de productos: " + productos.size(),
                productos,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/productos/detalle")
    @Operation(summary = "Obtener detalle o ficha técnica de un producto", description = "Busca la ficha técnica completa de un producto por su idProducto.")
    public ResponseEntity<ApiResponse<CatProductJsonDto>> obtenerDetalleProducto(@RequestBody ProductQueryRequest request) {
        if (request == null || request.getIdProducto() == null || request.getIdProducto().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("El idProducto es requerido", HttpStatus.BAD_REQUEST.value()));
        }
        return productService.getProductById(request.getIdProducto().trim())
                .map(p -> ResponseEntity.ok(ApiResponse.exitoso("Ficha técnica obtenida exitosamente.", p, HttpStatus.OK.value())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error("Producto no encontrado con idProducto: " + request.getIdProducto(), HttpStatus.NOT_FOUND.value())));
    }
}
