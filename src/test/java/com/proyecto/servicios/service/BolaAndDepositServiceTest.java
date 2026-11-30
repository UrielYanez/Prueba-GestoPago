package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.*;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.DepositoCuentaRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.Impl.ClienteServiceImpl;
import com.proyecto.servicios.service.Impl.CuentaServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BolaAndDepositServiceTest {

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private DepositoCuentaRepository depositoCuentaRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private CodigoPostalService codigoPostalService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private ClienteServiceImpl clienteService;
    private CuentaServiceImpl cuentaService;

    private Cliente clienteDueno;
    private Cliente clienteAjeno;
    private Usuario usuarioDueno;
    private Cuenta cuentaDueno;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        clienteService = new ClienteServiceImpl(clienteRepository, cuentaRepository, usuarioRepository, codigoPostalService, passwordEncoder);
        cuentaService = new CuentaServiceImpl(cuentaRepository, clienteRepository, usuarioRepository);
        cuentaService.setDepositoCuentaRepository(depositoCuentaRepository);
        cuentaService.setEmailService(emailService);

        clienteDueno = Cliente.builder()
                .id(1L)
                .nombre("Uriel")
                .apellidoPaterno("Aguayo")
                .correoElectronico("aguayomar77@gmail.com")
                .activo(true)
                .build();

        usuarioDueno = Usuario.builder()
                .id(10L)
                .correo("aguayomar77@gmail.com")
                .activo(true)
                .rol(RolEnum.CLIENTE)
                .cliente(clienteDueno)
                .build();

        clienteAjeno = Cliente.builder()
                .id(2L)
                .nombre("Otro")
                .apellidoPaterno("Cliente")
                .correoElectronico("otro@example.com")
                .activo(true)
                .build();

        cuentaDueno = Cuenta.builder()
                .id(100L)
                .numeroCuenta("1111222233")
                .saldo(new BigDecimal("250.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(clienteDueno)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void autenticarComo(String correo, String rol) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        correo,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + rol))
                )
        );
    }

    @Test
    void clienteNoPuedeModificarNiDesactivarOtroCliente() {
        autenticarComo("aguayomar77@gmail.com", "CLIENTE");
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(clienteAjeno));
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuarioDueno));

        ClienteActualizacionDto actDto = new ClienteActualizacionDto();
        actDto.setId(2L);
        actDto.setNombre("Hack");

        assertThrows(UnauthorizedOperationException.class, () -> clienteService.actualizar(actDto));

        ClienteBajaRequestDto bajaDto = new ClienteBajaRequestDto();
        bajaDto.setId(2L);
        assertThrows(UnauthorizedOperationException.class, () -> clienteService.desactivar(bajaDto));
    }

    @Test
    void depositoAtomicoYProteccionBolaEnCuentas() {
        autenticarComo("aguayomar77@gmail.com", "CLIENTE");
        when(cuentaRepository.findByNumeroCuentaForUpdate("1111222233")).thenReturn(Optional.of(cuentaDueno));
        when(usuarioRepository.findByCorreo("aguayomar77@gmail.com")).thenReturn(Optional.of(usuarioDueno));
        when(cuentaRepository.save(any(Cuenta.class))).thenAnswer(i -> i.getArgument(0));

        DepositoCuentaRequestDto depDto = new DepositoCuentaRequestDto();
        depDto.setNumeroCuenta("1111222233");
        depDto.setMonto(new BigDecimal("500.00"));
        depDto.setConcepto("Fondeo web");

        CuentaResponseDto resp = cuentaService.depositar(depDto);
        assertEquals(new BigDecimal("750.00"), resp.getSaldo());

        ArgumentCaptor<DepositoCuenta> cap = ArgumentCaptor.forClass(DepositoCuenta.class);
        verify(depositoCuentaRepository).save(cap.capture());
        assertEquals(new BigDecimal("250.00"), cap.getValue().getSaldoAnterior());
        assertEquals(new BigDecimal("750.00"), cap.getValue().getSaldoNuevo());
        assertEquals(new BigDecimal("500.00"), cap.getValue().getMonto());
        assertTrue(cap.getValue().getFolio().startsWith("DEP-"));
        verify(emailService).enviarComprobanteDeposito(
                eq("aguayomar77@gmail.com"),
                contains("Uriel"),
                any(DepositoCuenta.class)
        );

        Cuenta cuentaAjena = Cuenta.builder()
                .id(200L)
                .numeroCuenta("9999888877")
                .saldo(new BigDecimal("100.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(clienteAjeno)
                .build();
        when(cuentaRepository.findByNumeroCuentaForUpdate("9999888877")).thenReturn(Optional.of(cuentaAjena));

        DepositoCuentaRequestDto depAjeno = new DepositoCuentaRequestDto();
        depAjeno.setNumeroCuenta("9999888877");
        depAjeno.setMonto(new BigDecimal("100.00"));

        assertThrows(UnauthorizedOperationException.class, () -> cuentaService.depositar(depAjeno));
    }

    @Test
    void clientePuedeAbrirCuentaPropiaConLimiteDeCinco() {
        autenticarComo("aguayomar77@gmail.com", "CLIENTE");
        when(usuarioRepository.findByCorreo("aguayomar77@gmail.com")).thenReturn(Optional.of(usuarioDueno));
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(clienteDueno));
        when(cuentaRepository.findByClienteId(1L)).thenReturn(List.of(cuentaDueno));
        when(cuentaRepository.findByNumeroCuenta(any())).thenReturn(Optional.empty());
        when(cuentaRepository.save(any(Cuenta.class))).thenAnswer(i -> i.getArgument(0));

        CuentaResponseDto creada = cuentaService.crearCuenta(new CuentaCreacionRequestDto());
        assertNotNull(creada.getNumeroCuenta());
        assertEquals(BigDecimal.ZERO, creada.getSaldo());

        when(cuentaRepository.findByClienteId(1L)).thenReturn(List.of(
                cuentaDueno, cuentaDueno, cuentaDueno, cuentaDueno, cuentaDueno
        ));
        assertThrows(BusinessRuleException.class, () -> cuentaService.crearCuenta(new CuentaCreacionRequestDto()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void historialDepositosFiltraCorrectamenteYBloqueaBola() {
        autenticarComo("aguayomar77@gmail.com", "CLIENTE");
        when(usuarioRepository.findByCorreo("aguayomar77@gmail.com")).thenReturn(Optional.of(usuarioDueno));
        when(cuentaRepository.findByClienteId(1L)).thenReturn(List.of(cuentaDueno));

        HistorialDepositosRequestDto badCuenta = HistorialDepositosRequestDto.builder()
                .numeroCuenta("9999888877")
                .build();
        assertThrows(UnauthorizedOperationException.class, () -> cuentaService.obtenerHistorialDepositos(badCuenta));

        HistorialDepositosRequestDto badMonto = HistorialDepositosRequestDto.builder()
                .montoMin(new BigDecimal("500"))
                .montoMax(new BigDecimal("100"))
                .build();
        assertThrows(BusinessRuleException.class, () -> cuentaService.obtenerHistorialDepositos(badMonto));

        HistorialDepositosRequestDto badFecha = HistorialDepositosRequestDto.builder()
                .fechaInicio(LocalDate.of(2026, 11, 20))
                .fechaFin(LocalDate.of(2026, 11, 10))
                .build();
        assertThrows(BusinessRuleException.class, () -> cuentaService.obtenerHistorialDepositos(badFecha));

        DepositoCuenta dep = DepositoCuenta.builder()
                .id(1L)
                .folio("DEP-20261127120000-0001")
                .cuenta(cuentaDueno)
                .numeroCuenta("1111222233")
                .monto(new BigDecimal("500.00"))
                .saldoAnterior(new BigDecimal("250.00"))
                .saldoNuevo(new BigDecimal("750.00"))
                .concepto("Fondeo web")
                .origen("DEPOSITO_DIRECTO")
                .fechaDeposito(LocalDateTime.now())
                .build();

        when(depositoCuentaRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(dep)));
        when(depositoCuentaRepository.findAll(any(Specification.class)))
                .thenReturn(List.of(dep));

        HistorialDepositosRequestDto filtro = HistorialDepositosRequestDto.builder()
                .numeroCuenta("1111222233")
                .montoMin(new BigDecimal("100"))
                .montoMax(new BigDecimal("1000"))
                .build();
        HistorialDepositosResponseDto res = cuentaService.obtenerHistorialDepositos(filtro);
        assertEquals(1, res.getTotalOperaciones());
        assertEquals(new BigDecimal("500.00"), res.getTotalDepositado());
        assertEquals(new BigDecimal("500.00"), res.getPromedioDeposito());
        assertEquals(1, res.getPagina().getContenido().size());
        assertEquals("DEP-20261127120000-0001", res.getPagina().getContenido().get(0).getFolio());
    }
}
