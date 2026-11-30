package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.model.AdminActualizacionUsuarioDto;
import com.proyecto.servicios.model.AdminResumenResponseDto;
import com.proyecto.servicios.model.ClienteBajaRequestDto;
import com.proyecto.servicios.model.ClienteResponseDto;
import com.proyecto.servicios.model.UsuarioResponseDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.gestopago.ProductoCambioEstadoRequestDto;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.*;
import com.proyecto.servicios.service.Impl.AdminServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceEnhancedTest {

    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private CuentaRepository cuentaRepository;
    @Mock
    private TransaccionPagoRepository transaccionPagoRepository;
    @Mock
    private CatProductMongoRepository catProductMongoRepository;
    @Mock
    private DepositoCuentaRepository depositoCuentaRepository;

    private AdminServiceImpl adminService;

    @BeforeEach
    void setUp() {
        adminService = new AdminServiceImpl(
                clienteRepository,
                usuarioRepository,
                cuentaRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                new BCryptPasswordEncoder()
        );
        adminService.setDepositoCuentaRepository(depositoCuentaRepository);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "aguayomar77@outlook.com",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void resetear2faGeneraNuevoSecretoYDesmarcaTotpHabilitado() {
        Usuario target = Usuario.builder()
                .id(5L)
                .correo("cliente@gmail.com")
                .rol(RolEnum.CLIENTE)
                .activo(true)
                .totpSecret("OLDSECRET")
                .totpHabilitado(true)
                .ultimoCodigo2faUsado("123456")
                .build();
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(target));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));

        AdminActualizacionUsuarioDto dto = new AdminActualizacionUsuarioDto();
        dto.setId(5L);
        dto.setResetear2fa(true);

        UsuarioResponseDto res = adminService.actualizarUsuario(dto);
        assertFalse(Boolean.TRUE.equals(res.getTotpHabilitado()));
        assertNotEquals("OLDSECRET", target.getTotpSecret());
        assertNull(target.getUltimoCodigo2faUsado());
    }

    @Test
    void reactivarClienteReactivaUsuarioYPrimeraCuenta() {
        Usuario user = Usuario.builder().id(8L).correo("inactivo@gmail.com").activo(false).build();
        Cuenta cta = Cuenta.builder().id(12L).numeroCuenta("1234567890").saldo(BigDecimal.TEN).estatus(EstatusCuenta.INACTIVA).build();
        Cliente cl = Cliente.builder()
                .id(3L)
                .nombre("Luis")
                .apellidoPaterno("Gomez")
                .correoElectronico("inactivo@gmail.com")
                .activo(false)
                .usuario(user)
                .cuentas(List.of(cta))
                .build();
        when(clienteRepository.findById(3L)).thenReturn(Optional.of(cl));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(i -> i.getArgument(0));

        ClienteBajaRequestDto req = new ClienteBajaRequestDto();
        req.setId(3L);
        ClienteResponseDto out = adminService.reactivarCliente(req);

        assertTrue(Boolean.TRUE.equals(out.getActivo()));
        assertTrue(Boolean.TRUE.equals(user.getActivo()));
        assertEquals(EstatusCuenta.ACTIVA, cta.getEstatus());
    }

    @Test
    void cambiarEstadoProductosActualizaLote() {
        CatProductMongo p1 = CatProductMongo.builder().idProducto("P1").status(ProductStatusEnum.ACTIVE).build();
        CatProductMongo p2 = CatProductMongo.builder().idProducto("P2").status(ProductStatusEnum.ACTIVE).build();
        when(catProductMongoRepository.findByIdProductoIn(List.of("P1", "P2"))).thenReturn(List.of(p1, p2));

        int count = adminService.cambiarEstadoProductos(
                new ProductoCambioEstadoRequestDto(List.of("P1", "P2"), ProductStatusEnum.INACTIVE)
        );

        assertEquals(2, count);
        assertEquals(ProductStatusEnum.INACTIVE, p1.getStatus());
        assertEquals(ProductStatusEnum.INACTIVE, p2.getStatus());
    }

    @Test
    void obtenerResumenCalculaMetricasExtendidas() {
        when(clienteRepository.count()).thenReturn(10L);
        when(clienteRepository.countByActivoTrue()).thenReturn(8L);
        when(usuarioRepository.count()).thenReturn(11L);
        when(usuarioRepository.countByActivoTrue()).thenReturn(9L);
        when(usuarioRepository.countBloqueados(any())).thenReturn(1L);
        when(usuarioRepository.countSesionesActivas(any())).thenReturn(3L);
        when(usuarioRepository.countByRol(RolEnum.ADMIN)).thenReturn(2L);
        when(cuentaRepository.count()).thenReturn(14L);
        when(cuentaRepository.countByEstatus(EstatusCuenta.ACTIVA)).thenReturn(12L);
        when(cuentaRepository.countByEstatus(EstatusCuenta.BLOQUEADA)).thenReturn(1L);
        when(cuentaRepository.countByEstatus(EstatusCuenta.INACTIVA)).thenReturn(1L);
        when(cuentaRepository.sumarSaldoGlobal()).thenReturn(new BigDecimal("25000.00"));
        when(transaccionPagoRepository.count()).thenReturn(50L);
        when(transaccionPagoRepository.countByEstado(EstadoTransaccion.EXITOSA)).thenReturn(45L);
        when(transaccionPagoRepository.countByEstado(EstadoTransaccion.RECHAZADA)).thenReturn(4L);
        when(transaccionPagoRepository.countByEstado(EstadoTransaccion.PENDIENTE_CONCILIACION)).thenReturn(1L);
        when(transaccionPagoRepository.sumarMontoPorEstado(EstadoTransaccion.EXITOSA)).thenReturn(new BigDecimal("9800.00"));
        when(depositoCuentaRepository.count()).thenReturn(20L);
        when(depositoCuentaRepository.sumarMontoTotalDepositos()).thenReturn(new BigDecimal("40000.00"));
        when(catProductMongoRepository.count()).thenReturn(300L);
        when(catProductMongoRepository.countByStatus(ProductStatusEnum.INACTIVE)).thenReturn(15L);

        AdminResumenResponseDto r = adminService.obtenerResumen();
        assertEquals(2L, r.getClientesInactivos());
        assertEquals(9L, r.getUsuariosActivos());
        assertEquals(3L, r.getSesionesActivas());
        assertEquals(12L, r.getCuentasActivas());
        assertEquals(new BigDecimal("9800.00"), r.getMontoTotalTransaccionesExitosas());
        assertEquals(new BigDecimal("40000.00"), r.getMontoTotalDepositos());
        assertEquals(285L, r.getProductosActivos());
        assertEquals(15L, r.getProductosInactivos());
    }
}
