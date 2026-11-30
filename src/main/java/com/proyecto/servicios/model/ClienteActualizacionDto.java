package com.proyecto.servicios.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ClienteActualizacionDto {

    @NotNull(message = "El ID del cliente es obligatorio para la actualización")
    private Long id;

    @Size(min = 2, max = 50, message = "El nombre debe tener entre 2 y 50 caracteres")
    @Pattern(regexp = "^(?=.*[a-zA-ZáéíóúÁÉÍÓÚñÑ])[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El nombre solo puede contener letras y espacios")
    private String nombre;

    @Size(max = 50, message = "El segundo nombre no puede exceder los 50 caracteres")
    @Pattern(regexp = "^$|^(?=.*[a-zA-ZáéíóúÁÉÍÓÚñÑ])[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El segundo nombre solo puede contener letras y espacios")
    private String segundoNombre;

    @Size(min = 2, max = 50, message = "El apellido paterno debe tener entre 2 y 50 caracteres")
    @Pattern(regexp = "^(?=.*[a-zA-ZáéíóúÁÉÍÓÚñÑ])[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El apellido paterno solo puede contener letras y espacios")
    private String apellidoPaterno;

    @Size(min = 2, max = 50, message = "El apellido materno debe tener entre 2 y 50 caracteres")
    @Pattern(regexp = "^(?=.*[a-zA-ZáéíóúÁÉÍÓÚñÑ])[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El apellido materno solo puede contener letras y espacios")
    private String apellidoMaterno;

    @Email(message = "El correo no tiene un formato válido")
    @Size(max = 100, message = "El correo no puede exceder los 100 caracteres")
    private String correoElectronico;

    @Pattern(regexp = "^\\d{10}$", message = "El teléfono móvil debe tener exactamente 10 dígitos")
    private String telefonoMovil;

    @Pattern(regexp = "^$|^\\d{10}$", message = "El teléfono alternativo debe contener exactamente 10 dígitos si es proporcionado")
    private String telefonoAlternativo;

    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String ocupacion;
    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String empresa;

    @Positive(message = "El ingreso mensual debe ser mayor a cero")
    private BigDecimal ingresoMensual;

    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String calle;
    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String numeroExterior;
    @Pattern(regexp = "^$|.*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String numeroInterior;
    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String colonia;
    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String municipio;
    @Pattern(regexp = ".*\\S.*", message = "El campo no puede contener únicamente espacios en blanco")
    private String estado;

    @Pattern(regexp = "^\\d{5}$", message = "El código postal debe tener exactamente 5 dígitos")
    private String codigoPostal;
}
