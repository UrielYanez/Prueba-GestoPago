package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.postgres.CodigoPostal;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.model.CodigoPostalResponseDto;
import com.proyecto.servicios.model.ColoniaOptionDto;
import com.proyecto.servicios.repositorys.postgres.CodigoPostalRepository;
import com.proyecto.servicios.service.CodigoPostalService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CodigoPostalServiceImpl implements CodigoPostalService {

    private final CodigoPostalRepository codigoPostalRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(readOnly = true)
    public CodigoPostalResponseDto consultarPorCp(String cp) {
        String cpLimpio = cp != null ? cp.trim() : "";
        CodigoPostal entidad = codigoPostalRepository.findById(cpLimpio)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró información para el código postal: " + cpLimpio));

        List<ColoniaOptionDto> colonias = parsearColonias(entidad.getColonias());
        return CodigoPostalResponseDto.builder()
                .codigoPostal(entidad.getCp())
                .estado(entidad.getEstado())
                .municipio(entidad.getMunicipio())
                .ciudad(entidad.getCiudad())
                .colonias(colonias)
                .build();
    }

    private List<ColoniaOptionDto> parsearColonias(String coloniasJson) {
        if (coloniasJson == null || coloniasJson.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(coloniasJson, new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
