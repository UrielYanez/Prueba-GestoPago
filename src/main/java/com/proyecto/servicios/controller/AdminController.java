package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.*;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductQueryRequest;
import com.proyecto.servicios.model.gestopago.ProductoAdminRequestDto;
import com.proyecto.servicios.model.gestopago.ProductoCambioEstadoRequestDto;
import com.proyecto.servicios.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Tag(name = "Administración", description = "Panel de control total exclusivo para rol ADMIN")
public class AdminController {

    private final AdminService adminService;

    @PostMapping("/resumen")
    @Operation(summary = "Obtener resumen y KPIs globales del sistema")
    public ResponseEntity<ApiResponse<AdminResumenResponseDto>> obtenerResumen() {
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Resumen administrativo obtenido exitosamente.",
                adminService.obtenerResumen(),
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/productos")
    @Operation(summary = "Crear producto manualmente en catálogo")
    public ResponseEntity<ApiResponse<CatProductJsonDto>> crearProducto(
            @Valid @RequestBody ProductoAdminRequestDto dto) {
        CatProductJsonDto creado = adminService.crearProducto(dto);
        return new ResponseEntity<>(ApiResponse.exitoso(
                "Producto creado exitosamente.",
                creado,
                HttpStatus.CREATED.value()
        ), HttpStatus.CREATED);
    }

    @PatchMapping("/productos/actualizar")
    @Operation(summary = "Actualizar ficha de producto en catálogo")
    public ResponseEntity<ApiResponse<CatProductJsonDto>> actualizarProducto(
            @Valid @RequestBody ProductoAdminRequestDto dto) {
        CatProductJsonDto actualizado = adminService.actualizarProducto(dto);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Producto actualizado exitosamente.",
                actualizado,
                HttpStatus.OK.value()
        ));
    }

    @PatchMapping("/productos/cambiar-estado")
    @Operation(summary = "Cambiar estado en lote o individual de productos en catálogo")
    public ResponseEntity<ApiResponse<Integer>> cambiarEstadoProductos(
            @Valid @RequestBody ProductoCambioEstadoRequestDto dto) {
        int actualizados = adminService.cambiarEstadoProductos(dto);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Estado de " + actualizados + " producto(s) actualizado exitosamente.",
                actualizados,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/productos/eliminar")
    @Operation(summary = "Eliminar producto del catálogo")
    public ResponseEntity<ApiResponse<Void>> eliminarProducto(
            @RequestBody ProductQueryRequest request) {
        adminService.eliminarProducto(request);
        return ResponseEntity.ok(ApiResponse.exitoso("Producto eliminado exitosamente."));
    }

    @PostMapping("/usuarios/crear-admin")
    @Operation(summary = "Crear cuenta de administrador o usuario con rol asignado")
    public ResponseEntity<ApiResponse<UsuarioResponseDto>> crearUsuarioAdmin(
            @Valid @RequestBody AdminCreacionUsuarioDto dto) {
        UsuarioResponseDto creado = adminService.crearUsuarioAdmin(dto);
        return new ResponseEntity<>(ApiResponse.exitoso(
                "Usuario administrativo creado exitosamente.",
                creado,
                HttpStatus.CREATED.value()
        ), HttpStatus.CREATED);
    }

    @PatchMapping("/usuarios/actualizar")
    @Operation(summary = "Actualizar rol, estado, bloqueo, sesión o contraseña de un usuario")
    public ResponseEntity<ApiResponse<UsuarioResponseDto>> actualizarUsuario(
            @Valid @RequestBody AdminActualizacionUsuarioDto dto) {
        UsuarioResponseDto actualizado = adminService.actualizarUsuario(dto);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Usuario actualizado exitosamente.",
                actualizado,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/clientes/reactivar")
    @Operation(summary = "Reactivar cliente y usuario desde administración")
    public ResponseEntity<ApiResponse<ClienteResponseDto>> reactivarCliente(
            @Valid @RequestBody ClienteBajaRequestDto dto) {
        ClienteResponseDto reactivado = adminService.reactivarCliente(dto);
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Cliente reactivado exitosamente.",
                reactivado,
                HttpStatus.OK.value()
        ));
    }

    @PostMapping("/transacciones/buscar")
    @Operation(summary = "Auditoría global de transacciones de todos los clientes")
    public ResponseEntity<ApiResponse<PaginatedResponse<ComprobantePagoResponseDto>>> buscarTransacciones(
            @RequestBody(required = false) AdminTransaccionBusquedaRequestDto dto) {
        return ResponseEntity.ok(ApiResponse.exitoso(
                "Transacciones consultadas exitosamente.",
                adminService.buscarTransacciones(dto),
                HttpStatus.OK.value()
        ));
    }
}
