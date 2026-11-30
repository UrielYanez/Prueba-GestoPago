package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.ApiResponse;
import com.proyecto.servicios.model.ComprobantePagoResponseDto;
import com.proyecto.servicios.model.ConciliarPagoRequestDto;
import com.proyecto.servicios.model.HistorialPagosRequestDto;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.ProcesarCarritoRequestDto;
import com.proyecto.servicios.model.ProcesarPagoRequestDto;
import com.proyecto.servicios.model.ResultadoCarritoPagoResponseDto;
import com.proyecto.servicios.model.SolicitudPinRequestDto;
import com.proyecto.servicios.service.PagoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/pagos")
@RequiredArgsConstructor
@Tag(name = "Pagos y Transacciones", description = "Procesamiento de pagos con GestoPago, confirmación de seguridad OTP (2FA), conciliación e historial de operaciones")
public class PagoController {

    private final PagoService pagoService;

    @PostMapping("/solicitar-pin")
    @Operation(
            summary = "Solicitar código PIN de confirmación por correo",
            description = "Valida la identidad del cliente, cuenta activa y saldo suficiente, genera un PIN de seguridad de 6 dígitos (válido por 5 minutos) y lo envía al correo del titular."
    )
    public ResponseEntity<ApiResponse<Void>> solicitarPin(@Valid @RequestBody SolicitudPinRequestDto request) {
        pagoService.solicitarPin(request);
        ApiResponse<Void> respuesta = ApiResponse.exitoso(
                "Código PIN de confirmación enviado exitosamente al correo registrado del titular.",
                null,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/procesar")
    @Operation(
            summary = "Procesar pago y enviar a GestoPago",
            description = "Verifica identidad del cliente, catálogo de productos, concurrencia con bloqueo pesimista, idempotencia, PIN OTP, cifra con AES-256-CBC y ejecuta el pago con GestoPago."
    )
    public ResponseEntity<ApiResponse<ComprobantePagoResponseDto>> procesarPago(@Valid @RequestBody ProcesarPagoRequestDto request) {
        ComprobantePagoResponseDto comprobante = pagoService.procesarPago(request);
        ApiResponse<ComprobantePagoResponseDto> respuesta = ApiResponse.exitoso(
                "Pago procesado exitosamente.",
                comprobante,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/procesar-lote")
    @Operation(
            summary = "Procesar carrito de compras multi-producto",
            description = "Valida un único PIN OTP, verifica saldo total y procesa cada producto y cantidad seleccionada devolviendo resultados individuales y reembolsos automáticos en caso de rechazo."
    )
    public ResponseEntity<ApiResponse<ResultadoCarritoPagoResponseDto>> procesarCarrito(
            @Valid @RequestBody ProcesarCarritoRequestDto request) {
        ResultadoCarritoPagoResponseDto resultado = pagoService.procesarCarrito(request);
        ApiResponse<ResultadoCarritoPagoResponseDto> respuesta = ApiResponse.exitoso(
                "Lote de operaciones procesado.",
                resultado,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/conciliar")
    @Operation(
            summary = "Conciliar transacción pendiente por timeout (confirmTx.do)",
            description = "Consulta en GestoPago confirmTx.do el estado real de una transacción en PENDIENTE_CONCILIACION por UPC o por idOperacionCliente. Si fue aplicada (código 06), la consolida como EXITOSA; si no fue aplicada (código 70), la marca como RECHAZADA y reembolsa el saldo al cliente."
    )
    public ResponseEntity<ApiResponse<ComprobantePagoResponseDto>> conciliarPago(@Valid @RequestBody ConciliarPagoRequestDto request) {
        ComprobantePagoResponseDto comprobante = pagoService.conciliarPago(request);
        ApiResponse<ComprobantePagoResponseDto> respuesta = ApiResponse.exitoso(
                "Conciliación de transacción completada.",
                comprobante,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/historial")
    @Operation(
            summary = "Consultar historial paginado de operaciones exitosas",
            description = "Devuelve únicamente las compras exitosas asociadas al usuario autenticado, ordenadas cronológicamente de más reciente a más antigua."
    )
    public ResponseEntity<ApiResponse<PaginatedResponse<ComprobantePagoResponseDto>>> consultarHistorial(
            @RequestBody(required = false) HistorialPagosRequestDto request) {
        PaginatedResponse<ComprobantePagoResponseDto> historial = pagoService.consultarHistorialExitoso(request);
        ApiResponse<PaginatedResponse<ComprobantePagoResponseDto>> respuesta = ApiResponse.exitoso(
                "Historial de operaciones exitosas obtenido correctamente.",
                historial,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }
}
