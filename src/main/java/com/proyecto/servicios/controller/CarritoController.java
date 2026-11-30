package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.ApiResponse;
import com.proyecto.servicios.model.CarritoActualizarItemRequestDto;
import com.proyecto.servicios.model.CarritoAgregarRequestDto;
import com.proyecto.servicios.model.CarritoEliminarRequestDto;
import com.proyecto.servicios.model.CarritoResponseDto;
import com.proyecto.servicios.model.CarritoSeleccionarTodosRequestDto;
import com.proyecto.servicios.service.CarritoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST para el carrito persistente sincronizado entre web y móvil.
 * Cumple con los estándares del proyecto:
 * - Cero uso de @PathVariable y @RequestParam.
 * - Identidad resuelta únicamente desde el JWT autenticado.
 * - Respuestas estándar envueltas en ApiResponse.
 */
@RestController
@RequestMapping("/carrito")
@RequiredArgsConstructor
@Tag(name = "Carrito de Compras", description = "Persistencia y sincronización multiplataforma del carrito de productos del usuario autenticado")
public class CarritoController {

    private final CarritoService carritoService;

    @PostMapping("/mi-carrito")
    @Operation(
            summary = "Obtener carrito del usuario autenticado",
            description = "Recupera los productos guardados en el carrito del usuario autenticado hidratados con su ficha vigente del catálogo."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> obtenerMiCarrito() {
        CarritoResponseDto carrito = carritoService.obtenerMiCarrito();
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Carrito obtenido exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/agregar")
    @Operation(
            summary = "Agregar producto al carrito",
            description = "Agrega un producto activo del catálogo al carrito del usuario autenticado o incrementa su cantidad (máximo 10)."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> agregarItem(
            @Valid @RequestBody CarritoAgregarRequestDto request) {
        CarritoResponseDto carrito = carritoService.agregarItem(request);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Producto agregado al carrito exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }

    @PatchMapping("/actualizar")
    @Operation(
            summary = "Actualizar cantidad, selección o monto variable de un producto del carrito",
            description = "Actualiza el ítem del usuario autenticado por idProducto; si cantidad es 0, lo elimina del carrito."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> actualizarItem(
            @Valid @RequestBody CarritoActualizarItemRequestDto request) {
        CarritoResponseDto carrito = carritoService.actualizarItem(request);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Producto del carrito actualizado exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }

    @PatchMapping("/seleccionar-todos")
    @Operation(
            summary = "Seleccionar o deseleccionar todos los productos del carrito",
            description = "Marca o desmarca todos los productos guardados en el carrito del usuario autenticado."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> seleccionarTodos(
            @Valid @RequestBody CarritoSeleccionarTodosRequestDto request) {
        CarritoResponseDto carrito = carritoService.seleccionarTodos(request);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Selección del carrito actualizada exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/eliminar")
    @Operation(
            summary = "Eliminar uno o varios productos del carrito",
            description = "Elimina los productos indicados por idProducto/idProductos del carrito del usuario autenticado."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> eliminarItems(
            @RequestBody CarritoEliminarRequestDto request) {
        CarritoResponseDto carrito = carritoService.eliminarItems(request);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Productos eliminados del carrito exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/vaciar")
    @Operation(
            summary = "Vaciar todo el carrito del usuario autenticado",
            description = "Elimina todos los productos guardados en el carrito del usuario autenticado."
    )
    public ResponseEntity<ApiResponse<CarritoResponseDto>> vaciarCarrito() {
        CarritoResponseDto carrito = carritoService.vaciarCarrito();
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Carrito vaciado exitosamente.",
                carrito,
                HttpStatus.OK.value()
        ));
    }
}
