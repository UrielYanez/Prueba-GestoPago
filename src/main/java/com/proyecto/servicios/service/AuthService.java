package com.proyecto.servicios.service;

import com.proyecto.servicios.model.ConfirmarVinculacion2faRequestDto;
import com.proyecto.servicios.model.IniciarVinculacion2faRequestDto;
import com.proyecto.servicios.model.LoginRequestDto;
import com.proyecto.servicios.model.LoginResponseDto;
import com.proyecto.servicios.model.Recuperar2faRequestDto;
import com.proyecto.servicios.model.RestablecerPasswordRequestDto;
import com.proyecto.servicios.model.SolicitudRecuperacionPasswordDto;
import com.proyecto.servicios.model.Verificar2faRequestDto;

public interface AuthService {
    LoginResponseDto login(LoginRequestDto request);
    LoginResponseDto verificar2fa(Verificar2faRequestDto request);
    LoginResponseDto recuperar2fa(Recuperar2faRequestDto request);
    LoginResponseDto iniciarVinculacion2fa(IniciarVinculacion2faRequestDto request);
    LoginResponseDto confirmarVinculacion2fa(ConfirmarVinculacion2faRequestDto request);
    void solicitarRecuperacionPassword(SolicitudRecuperacionPasswordDto request);
    void restablecerPassword(RestablecerPasswordRequestDto request);
    void logout();
    LoginResponseDto obtenerEstadoSesionActual();
}
