package com.proyecto.servicios.model;

import com.proyecto.servicios.entity.postgres.RolEnum;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminActualizacionUsuarioDto {

    @NotNull(message = "El ID del usuario es obligatorio")
    private Long id;

    private RolEnum rol;
    private Boolean activo;
    private Boolean desbloquear;
    private Boolean forzarCierreSesion;

    @Pattern(
            regexp = "^$|^(?=.*\\d)(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!_\\-]).{8,}$",
            message = "La contraseña debe tener mínimo 8 caracteres, una mayúscula, una minúscula, un número y un carácter especial"
    )
    private String nuevaPassword;
}
