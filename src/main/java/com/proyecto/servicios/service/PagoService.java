package com.proyecto.servicios.service;

import com.proyecto.servicios.model.ComprobantePagoResponseDto;
import com.proyecto.servicios.model.ConciliarPagoRequestDto;
import com.proyecto.servicios.model.HistorialPagosRequestDto;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.ProcesarCarritoRequestDto;
import com.proyecto.servicios.model.ProcesarPagoRequestDto;
import com.proyecto.servicios.model.ResultadoCarritoPagoResponseDto;
import com.proyecto.servicios.model.SolicitudPinRequestDto;

public interface PagoService {

    void solicitarPin(SolicitudPinRequestDto request);

    ComprobantePagoResponseDto procesarPago(ProcesarPagoRequestDto request);

    ResultadoCarritoPagoResponseDto procesarCarrito(ProcesarCarritoRequestDto request);

    ComprobantePagoResponseDto conciliarPago(ConciliarPagoRequestDto request);

    PaginatedResponse<ComprobantePagoResponseDto> consultarHistorialExitoso(HistorialPagosRequestDto request);
}
