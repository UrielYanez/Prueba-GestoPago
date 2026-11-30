package com.proyecto.servicios.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UsuarioResponseDto {
    private Long id;
    private Long clienteId;
    private String correo;
    private String rol;
    private Boolean activo;
    private Boolean bloqueado;
    private Boolean totpHabilitado;
    private Boolean sesionActiva;
    private String plataformaActiva;
    private Integer intentosFallidosAuth;
    private java.time.LocalDateTime fechaInicioSesion;
    private java.time.LocalDateTime bloqueadoHasta;
    private java.time.LocalDateTime fechaCreacion;
    private java.time.LocalDateTime fechaActualizacion;
}
