package com.proyecto.servicios.service;

import com.proyecto.servicios.model.*;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductQueryRequest;
import com.proyecto.servicios.model.gestopago.ProductoAdminRequestDto;

public interface AdminService {
    AdminResumenResponseDto obtenerResumen();
    CatProductJsonDto crearProducto(ProductoAdminRequestDto dto);
    CatProductJsonDto actualizarProducto(ProductoAdminRequestDto dto);
    void eliminarProducto(ProductQueryRequest request);
    UsuarioResponseDto crearUsuarioAdmin(AdminCreacionUsuarioDto dto);
    UsuarioResponseDto actualizarUsuario(AdminActualizacionUsuarioDto dto);
    PaginatedResponse<ComprobantePagoResponseDto> buscarTransacciones(AdminTransaccionBusquedaRequestDto dto);
}
