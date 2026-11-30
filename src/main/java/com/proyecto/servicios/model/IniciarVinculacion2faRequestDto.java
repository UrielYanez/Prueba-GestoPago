package com.proyecto.servicios.model;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class IniciarVinculacion2faRequestDto {

    @NotBlank(message = "Tu contraseña actual es obligatoria para reconfigurar Google Authenticator")
    private String password;
}
