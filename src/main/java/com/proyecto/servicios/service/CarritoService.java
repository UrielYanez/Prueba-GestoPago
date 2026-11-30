package com.proyecto.servicios.service;

import com.proyecto.servicios.model.CarritoActualizarItemRequestDto;
import com.proyecto.servicios.model.CarritoAgregarRequestDto;
import com.proyecto.servicios.model.CarritoEliminarRequestDto;
import com.proyecto.servicios.model.CarritoResponseDto;
import com.proyecto.servicios.model.CarritoSeleccionarTodosRequestDto;

public interface CarritoService {

    CarritoResponseDto obtenerMiCarrito();

    CarritoResponseDto agregarItem(CarritoAgregarRequestDto request);

    CarritoResponseDto actualizarItem(CarritoActualizarItemRequestDto request);

    CarritoResponseDto seleccionarTodos(CarritoSeleccionarTodosRequestDto request);

    CarritoResponseDto eliminarItems(CarritoEliminarRequestDto request);

    CarritoResponseDto vaciarCarrito();
}
