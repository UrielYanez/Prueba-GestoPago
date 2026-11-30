package com.proyecto.servicios.service;

import com.proyecto.servicios.model.CodigoPostalResponseDto;

public interface CodigoPostalService {
    CodigoPostalResponseDto consultarPorCp(String cp);
}
