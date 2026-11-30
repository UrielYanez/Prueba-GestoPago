package com.proyecto.servicios.service;

import com.proyecto.servicios.config.JwtUtil;
import com.proyecto.servicios.entity.postgres.Cliente;
import com.proyecto.servicios.entity.postgres.RolEnum;
import com.proyecto.servicios.entity.postgres.Usuario;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.InvalidCredentialsException;
import com.proyecto.servicios.model.LoginResponseDto;
import com.proyecto.servicios.model.RestablecerPasswordRequestDto;
import com.proyecto.servicios.model.SolicitudRecuperacionPasswordDto;
import com.proyecto.servicios.model.Verificar2faRequestDto;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.Impl.AuthServiceImpl;
import com.proyecto.servicios.util.TotpUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthPasswordResetAndRoleTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private EmailService emailService;

    private TotpUtil totpUtil;
    private JwtUtil jwtUtil;
    private PasswordEncoder passwordEncoder;
    private AuthServiceImpl authService;
    private Usuario adminUsuario;

    @BeforeEach
    void setUp() throws Exception {
        totpUtil = new TotpUtil();
        jwtUtil = new JwtUtil();
        passwordEncoder = new BCryptPasswordEncoder();

        Field secretField = JwtUtil.class.getDeclaredField("secretKey");
        secretField.setAccessible(true);
        secretField.set(jwtUtil, "EstaEsUnaClaveSecretaMuyLargaYSeguraParaFirmarTokensJWTEnElProyectoServicios2026");

        Field expField = JwtUtil.class.getDeclaredField("expirationMs");
        expField.setAccessible(true);
        expField.set(jwtUtil, 3600000L);

        Field challengeExpField = JwtUtil.class.getDeclaredField("challengeExpirationMs");
        challengeExpField.setAccessible(true);
        challengeExpField.set(jwtUtil, 180000L);

        Field kidField = JwtUtil.class.getDeclaredField("keyId");
        kidField.setAccessible(true);
        kidField.set(jwtUtil, "gestopago-jwt-key-2026-v1");

        authService = new AuthServiceImpl(
                usuarioRepository,
                cuentaRepository,
                passwordEncoder,
                jwtUtil,
                totpUtil,
                emailService
        );

        Cliente cliente = Cliente.builder()
                .id(7L)
                .nombre("Omar")
                .apellidoPaterno("Aguayo")
                .correoElectronico("aguayomar77@outlook.com")
                .activo(true)
                .build();

        adminUsuario = Usuario.builder()
                .id(20L)
                .correo("aguayomar77@outlook.com")
                .password(passwordEncoder.encode("Linux_123"))
                .activo(true)
                .rol(RolEnum.ADMIN)
                .cliente(cliente)
                .totpSecret(totpUtil.generarSecretoBase32())
                .totpHabilitado(true)
                .intentosFallidosAuth(0)
                .resetPasswordIntentos(0)
                .build();
    }

    @Test
    void verificar2faIncluyeRolAdminEnJwtYRespuesta() {
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@outlook.com")).thenReturn(Optional.of(adminUsuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(cuentaRepository.findByClienteId(7L)).thenReturn(List.of());

        String challenge = jwtUtil.generarChallengeToken("aguayomar77@outlook.com", "WEB");
        String code = totpUtil.generarCodigoActual(adminUsuario.getTotpSecret());

        Verificar2faRequestDto req = Verificar2faRequestDto.builder()
                .challengeToken(challenge)
                .codigo2fa(code)
                .forzarCierreSesion(true)
                .build();

        LoginResponseDto resp = authService.verificar2fa(req);

        assertEquals("ADMIN", resp.getRol());
        assertEquals("ADMIN", jwtUtil.extraerRol(resp.getToken()));
    }

    @Test
    void flujoRecuperacionPasswordYInvalidacionDeSesion() {
        adminUsuario.setSessionIdActivo("sesion-previa-123");
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@outlook.com")).thenReturn(Optional.of(adminUsuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        SolicitudRecuperacionPasswordDto solDto = new SolicitudRecuperacionPasswordDto();
        solDto.setCorreo("aguayomar77@outlook.com");
        authService.solicitarRecuperacionPassword(solDto);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).enviarCodigoRecuperacionPassword(eq("aguayomar77@outlook.com"), anyString(), otpCaptor.capture());
        String otp = otpCaptor.getValue();
        assertTrue(otp.matches("^\\d{6}$"));

        RestablecerPasswordRequestDto wrongReq = new RestablecerPasswordRequestDto();
        wrongReq.setCorreo("aguayomar77@outlook.com");
        wrongReq.setCodigo("000000".equals(otp) ? "999999" : "000000");
        wrongReq.setNuevaPassword("Nueva_1234");
        assertThrows(InvalidCredentialsException.class, () -> authService.restablecerPassword(wrongReq));
        assertEquals(1, adminUsuario.getResetPasswordIntentos());

        RestablecerPasswordRequestDto validReq = new RestablecerPasswordRequestDto();
        validReq.setCorreo("aguayomar77@outlook.com");
        validReq.setCodigo(otp);
        validReq.setNuevaPassword("Nueva_1234");
        authService.restablecerPassword(validReq);

        assertTrue(passwordEncoder.matches("Nueva_1234", adminUsuario.getPassword()));
        assertNull(adminUsuario.getResetPasswordHash());
        assertNull(adminUsuario.getSessionIdActivo());
        verify(emailService).enviarConfirmacionCambioPassword(eq("aguayomar77@outlook.com"), anyString());
    }

    @Test
    void solicitarRecuperacionNoExponeUsuarioInexistente() {
        when(usuarioRepository.findByCorreoIgnoreCase("noexiste@example.com")).thenReturn(Optional.empty());
        SolicitudRecuperacionPasswordDto solDto = new SolicitudRecuperacionPasswordDto();
        solDto.setCorreo("noexiste@example.com");

        assertDoesNotThrow(() -> authService.solicitarRecuperacionPassword(solDto));
        verifyNoInteractions(emailService);
    }

    @Test
    void restablecerPasswordFallaSiCodigoExpiro() {
        adminUsuario.setResetPasswordHash(passwordEncoder.encode("123456"));
        adminUsuario.setResetPasswordExpiracion(LocalDateTime.now(ZoneId.of("America/Mexico_City")).minusMinutes(1));
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@outlook.com")).thenReturn(Optional.of(adminUsuario));

        RestablecerPasswordRequestDto req = new RestablecerPasswordRequestDto();
        req.setCorreo("aguayomar77@outlook.com");
        req.setCodigo("123456");
        req.setNuevaPassword("Nueva_1234");

        assertThrows(BusinessRuleException.class, () -> authService.restablecerPassword(req));
    }
}
