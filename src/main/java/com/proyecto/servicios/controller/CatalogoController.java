package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.ApiResponse;
import com.proyecto.servicios.model.CodigoPostalRequestDto;
import com.proyecto.servicios.model.CodigoPostalResponseDto;
import com.proyecto.servicios.service.CodigoPostalService;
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
@RequestMapping("/catalogos")
@RequiredArgsConstructor
@Tag(name = "Catálogos", description = "Consulta de códigos postales oficiales SEPOMEX")
public class CatalogoController {

    private final CodigoPostalService codigoPostalService;

    @PostMapping("/codigo-postal")
    @Operation(summary = "Consultar colonias, municipio y estado por código postal")
    public ResponseEntity<ApiResponse<CodigoPostalResponseDto>> consultarCodigoPostal(
            @Valid @RequestBody CodigoPostalRequestDto request) {
        CodigoPostalResponseDto datos = codigoPostalService.consultarPorCp(request.getCodigoPostal());
        ApiResponse<CodigoPostalResponseDto> respuesta = ApiResponse.exitoso(
                "Código postal consultado exitosamente.",
                datos,
                HttpStatus.OK.value()
        );
        return ResponseEntity.ok(respuesta);
    }
}
