package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.client.GestoPagoTransactionClient;
import com.proyecto.servicios.config.JwtAuthFilter;
import com.proyecto.servicios.config.JwtUtil;
import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.ConfirmacionPin;
import com.proyecto.servicios.entity.postgres.Cuenta;
import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import com.proyecto.servicios.entity.postgres.Cliente;
import com.proyecto.servicios.entity.postgres.EstadoTransaccion;
import com.proyecto.servicios.entity.postgres.EstatusCuenta;
import com.proyecto.servicios.entity.postgres.RolEnum;
import com.proyecto.servicios.entity.postgres.TransaccionPago;
import com.proyecto.servicios.entity.postgres.Usuario;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.util.AesEncryptionUtil;
import org.mockito.ArgumentCaptor;
import com.proyecto.servicios.model.AdminActualizacionUsuarioDto;
import com.proyecto.servicios.model.ClienteActualizacionDto;
import com.proyecto.servicios.model.ClienteRegistroDto;
import com.proyecto.servicios.model.DepositoCuentaRequestDto;
import com.proyecto.servicios.model.ItemCarritoPagoDto;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.ProcesarCarritoRequestDto;
import com.proyecto.servicios.model.ProcesarPagoRequestDto;
import com.proyecto.servicios.model.ResultadoCarritoPagoResponseDto;
import com.proyecto.servicios.model.SolicitudPinRequestDto;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatalogoFiltrosResponseDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.gestopago.ProductoAdminRequestDto;
import com.proyecto.servicios.model.gestopago.ProductoBusquedaRequestDto;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.ConfirmacionPinRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.Impl.AdminServiceImpl;
import com.proyecto.servicios.service.Impl.EmailServiceImpl;
import com.proyecto.servicios.service.Impl.PagoServiceImpl;
import com.proyecto.servicios.service.Impl.ProductServiceImpl;
import com.proyecto.servicios.util.TotpUtil;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.FilterChain;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityAuditAndWhitespaceTest {

    private Validator validator;
    private JwtUtil jwtUtil;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private TransaccionPagoRepository transaccionPagoRepository;

    @Mock
    private CatProductMongoRepository catProductMongoRepository;

    @Mock
    private GestoPagoProductClient productClient;

    @Mock
    private ConfirmacionPinRepository confirmacionPinRepository;

    @Mock
    private EmailService emailService;

    @BeforeEach
    void setUp() throws Exception {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        jwtUtil = new JwtUtil();
        setPrivateField(jwtUtil, "secretKey", "EstaEsUnaClaveSecretaMuyLargaYSeguraParaFirmarTokensJWTEnElProyectoServicios2026");
        setPrivateField(jwtUtil, "expirationMs", 3600000L);
        setPrivateField(jwtUtil, "challengeExpirationMs", 180000L);
        setPrivateField(jwtUtil, "keyId", "gestopago-jwt-key-2026-v1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setPrivateField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void rechazaEspaciosEnBlancoEnDtosCriticos() {
        ClienteActualizacionDto actDto = new ClienteActualizacionDto();
        actDto.setId(1L);
        actDto.setNombre("   ");
        actDto.setCalle("   ");
        actDto.setNumeroExterior("   ");
        actDto.setColonia("   ");
        actDto.setMunicipio("   ");
        actDto.setEstado("   ");
        actDto.setOcupacion("   ");
        actDto.setEmpresa("   ");

        Set<ConstraintViolation<ClienteActualizacionDto>> violAct = validator.validate(actDto);
        assertEquals(8, violAct.size());

        ClienteRegistroDto regDto = new ClienteRegistroDto();
        regDto.setNombre("   ");
        regDto.setSegundoNombre("   ");
        regDto.setColonia("   ");
        Set<ConstraintViolation<ClienteRegistroDto>> violReg = validator.validate(regDto);
        assertTrue(violReg.stream().anyMatch(v -> "nombre".equals(v.getPropertyPath().toString())));
        assertTrue(violReg.stream().anyMatch(v -> "segundoNombre".equals(v.getPropertyPath().toString())));
        assertTrue(violReg.stream().anyMatch(v -> "colonia".equals(v.getPropertyPath().toString())));

        ProcesarPagoRequestDto pagoDto = ProcesarPagoRequestDto.builder()
                .numeroCuenta("          ")
                .idServicio("133")
                .idProducto("406")
                .precio(new BigDecimal("50.00"))
                .bandera(true)
                .pin("      ")
                .build();
        Set<ConstraintViolation<ProcesarPagoRequestDto>> violPago = validator.validate(pagoDto);
        assertTrue(violPago.stream().anyMatch(v -> "numeroCuenta".equals(v.getPropertyPath().toString())));
        assertTrue(violPago.stream().anyMatch(v -> "pin".equals(v.getPropertyPath().toString())));

        SolicitudPinRequestDto pinDto = SolicitudPinRequestDto.builder()
                .numeroCuenta("   ")
                .monto(new BigDecimal("10.00"))
                .concepto("   ")
                .build();
        Set<ConstraintViolation<SolicitudPinRequestDto>> violPin = validator.validate(pinDto);
        assertTrue(violPin.stream().anyMatch(v -> "numeroCuenta".equals(v.getPropertyPath().toString())));
        assertTrue(violPin.stream().anyMatch(v -> "concepto".equals(v.getPropertyPath().toString())));

        DepositoCuentaRequestDto depDto = new DepositoCuentaRequestDto();
        depDto.setNumeroCuenta("   ");
        depDto.setMonto(new BigDecimal("100.00"));
        depDto.setConcepto("   ");
        Set<ConstraintViolation<DepositoCuentaRequestDto>> violDep = validator.validate(depDto);
        assertTrue(violDep.stream().anyMatch(v -> "numeroCuenta".equals(v.getPropertyPath().toString())));
        assertTrue(violDep.stream().anyMatch(v -> "concepto".equals(v.getPropertyPath().toString())));

        ProductoAdminRequestDto prodDto = ProductoAdminRequestDto.builder()
                .idProducto("100")
                .idServicio("10")
                .servicio("Telcel")
                .producto("Recarga 100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .tipoFront("   ")
                .legend("   ")
                .build();
        Set<ConstraintViolation<ProductoAdminRequestDto>> violProd = validator.validate(prodDto);
        assertTrue(violProd.stream().anyMatch(v -> "tipoFront".equals(v.getPropertyPath().toString())));
        assertTrue(violProd.stream().anyMatch(v -> "legend".equals(v.getPropertyPath().toString())));
    }

    @Test
    void jwtFilterRechazaTokenSiSessionIdActivoEsNullDespuesDeLogout() throws Exception {
        String token = jwtUtil.generarTokenSesion("aguayomar77@gmail.com", "sid-123", "WEB", "CLIENTE");
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("aguayomar77@gmail.com")
                .activo(true)
                .rol(RolEnum.CLIENTE)
                .sessionIdActivo(null)
                .build();

        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuario));

        JwtAuthFilter filter = new JwtAuthFilter(jwtUtil, usuarioRepository);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/clientes/mi-perfil");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(req.getAttribute(JwtAuthFilter.ATTR_AUTH_ERROR));
        verify(chain).doFilter(req, res);
    }

    @Test
    void jwtFilterAutenticaDesdeCookieHttpOnly() throws Exception {
        String token = jwtUtil.generarTokenSesion("aguayomar77@gmail.com", "sid-cookie-1", "WEB", "CLIENTE");
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("aguayomar77@gmail.com")
                .activo(true)
                .rol(RolEnum.CLIENTE)
                .sessionIdActivo("sid-cookie-1")
                .fechaExpiracionSesion(LocalDateTime.now(ZoneId.of("America/Mexico_City")).plusHours(2))
                .build();

        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuario));

        JwtAuthFilter filter = new JwtAuthFilter(jwtUtil, usuarioRepository);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/sesion");
        req.setCookies(new jakarta.servlet.http.Cookie(JwtAuthFilter.AUTH_COOKIE_NAME, token));
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("aguayomar77@gmail.com", SecurityContextHolder.getContext().getAuthentication().getName());
        verify(chain).doFilter(req, res);
    }

    @Test
    void buscarProductosBloqueaInactivosParaNoAdminYEnriqueceImagenesYMetadatos() {
        CatProductMongo activo = CatProductMongo.builder()
                .idProducto("1")
                .idServicio("79")
                .servicio("Telmex")
                .producto("Pago Telmex")
                .precio(15.0)
                .idCatTipoServicio("5")
                .tipoFront("2")
                .showAyuda(true)
                .tipoReferencia("b")
                .status(ProductStatusEnum.ACTIVE)
                .build();
        CatProductMongo inactivo = CatProductMongo.builder()
                .idProducto("2")
                .idServicio("99")
                .servicio("Prueba")
                .producto("Inactivo")
                .precio(50.0)
                .idCatTipoServicio("50")
                .tipoFront("1")
                .showAyuda(false)
                .tipoReferencia("a")
                .status(ProductStatusEnum.INACTIVE)
                .build();

        when(catProductMongoRepository.findAll()).thenReturn(List.of(activo, inactivo));
        ProductServiceImpl productService = new ProductServiceImpl(productClient, catProductMongoRepository);

        ProductoBusquedaRequestDto req = new ProductoBusquedaRequestDto();
        req.setIncluirInactivos(true);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cliente@test.com", null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))
        );
        PaginatedResponse<CatProductJsonDto> respCliente = productService.buscarProductosPaginado(req);
        assertEquals(1, respCliente.getTotalElementos());
        CatProductJsonDto dto = respCliente.getContenido().get(0);
        assertEquals("https://gestopago.portalventas.net/sistema/images/gestopago/servicios/79.png", dto.getImagenUrl());
        assertEquals("https://gestopago.portalventas.net/sistema/images/gestopago/referencias/79.jpg", dto.getImagenAyudaUrl());
        assertEquals("Número de servicio / cuenta o contrato", dto.getEtiquetaReferencia());
        assertTrue(dto.getEsMontoVariable());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@test.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );
        PaginatedResponse<CatProductJsonDto> respAdmin = productService.buscarProductosPaginado(req);
        assertEquals(2, respAdmin.getTotalElementos());
        assertEquals("Pagos Digitales y SPEI", respAdmin.getContenido().stream()
                .filter(p -> "50".equals(p.getIdCatTipoServicio()))
                .findFirst().orElseThrow().getNombreCategoria());
    }

    @Test
    void adminServiceImpideAutoDesactivacionYDegradarUltimoAdmin() {
        AdminServiceImpl adminService = new AdminServiceImpl(
                clienteRepository,
                usuarioRepository,
                cuentaRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                new BCryptPasswordEncoder()
        );

        Usuario adminActual = Usuario.builder()
                .id(10L)
                .correo("aguayomar77@outlook.com")
                .rol(RolEnum.ADMIN)
                .activo(true)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("aguayomar77@outlook.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(adminActual));

        AdminActualizacionUsuarioDto autoDesactivar = new AdminActualizacionUsuarioDto();
        autoDesactivar.setId(10L);
        autoDesactivar.setActivo(false);
        assertThrows(BusinessRuleException.class, () -> adminService.actualizarUsuario(autoDesactivar));

        AdminActualizacionUsuarioDto autoDegradar = new AdminActualizacionUsuarioDto();
        autoDegradar.setId(10L);
        autoDegradar.setRol(RolEnum.CLIENTE);
        assertThrows(BusinessRuleException.class, () -> adminService.actualizarUsuario(autoDegradar));

        Usuario otroAdmin = Usuario.builder()
                .id(11L)
                .correo("otroadmin@outlook.com")
                .rol(RolEnum.ADMIN)
                .activo(true)
                .build();
        when(usuarioRepository.findById(11L)).thenReturn(Optional.of(otroAdmin));
        when(usuarioRepository.countByRolAndActivoTrue(RolEnum.ADMIN)).thenReturn(1L);

        AdminActualizacionUsuarioDto desactivarUltimo = new AdminActualizacionUsuarioDto();
        desactivarUltimo.setId(11L);
        desactivarUltimo.setActivo(false);
        assertThrows(BusinessRuleException.class, () -> adminService.actualizarUsuario(desactivarUltimo));
    }

    @Test
    void solicitarPinImponeCooldownDe30Segundos() {
        PagoServiceImpl pagoService = new PagoServiceImpl(
                cuentaRepository,
                confirmacionPinRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                emailService,
                new BCryptPasswordEncoder(),
                null,
                null,
                null,
                usuarioRepository
        );

        Cliente cliente = Cliente.builder().id(1L).correoElectronico("aguayomar77@gmail.com").activo(true).build();
        Cuenta cuenta = Cuenta.builder()
                .id(5L)
                .numeroCuenta("5734100099")
                .saldo(new BigDecimal("1000.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();
        ConfirmacionPin pinReciente = ConfirmacionPin.builder()
                .id(9L)
                .cuenta(cuenta)
                .fechaCreacion(LocalDateTime.now(ZoneId.of("America/Mexico_City")).minusSeconds(10))
                .build();

        when(cuentaRepository.findByNumeroCuenta("5734100099")).thenReturn(Optional.of(cuenta));
        when(confirmacionPinRepository.findTopByCuentaIdOrderByFechaCreacionDesc(5L)).thenReturn(Optional.of(pinReciente));

        SolicitudPinRequestDto req = SolicitudPinRequestDto.builder()
                .numeroCuenta("5734100099")
                .monto(new BigDecimal("50.00"))
                .concepto("Recarga")
                .build();

        assertThrows(BusinessRuleException.class, () -> pagoService.solicitarPin(req));
        verify(emailService, never()).enviarPinTransaccion(any(), any(), any(), any(), any());
    }

    @Test
    void rechazoConVolcadoLargoDeProveedorSeSanitizaYReembolsaSaldo() throws Exception {
        AesEncryptionUtil aesEncryptionUtil = mock(AesEncryptionUtil.class);
        GestoPagoTransactionClient txClient = mock(GestoPagoTransactionClient.class);
        GestoPagoTokenService tokenService = mock(GestoPagoTokenService.class);
        org.springframework.security.crypto.password.PasswordEncoder encoder = new BCryptPasswordEncoder();

        PagoServiceImpl pagoService = new PagoServiceImpl(
                cuentaRepository,
                confirmacionPinRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                emailService,
                encoder,
                aesEncryptionUtil,
                txClient,
                tokenService,
                usuarioRepository
        );
        setPrivateField(pagoService, "apiKey", "test-api-key");
        setPrivateField(pagoService, "defaultUnidad", "083");
        setPrivateField(pagoService, "idDistribuidor", 83);
        setPrivateField(pagoService, "codigoDispositivo", "GPS83-TPV-17");

        TotpUtil totpUtil = new TotpUtil();
        String secret = totpUtil.generarSecretoBase32();
        String validOtp = totpUtil.generarCodigoActual(secret);
        pagoService.setTotpUtil(totpUtil);

        Cliente cliente = Cliente.builder().id(1L).correoElectronico("aguayomar77@gmail.com").activo(true).build();
        Usuario usuario = Usuario.builder().id(1L).correo("aguayomar77@gmail.com").activo(true).totpSecret(secret).cliente(cliente).build();
        Cuenta cuenta = Cuenta.builder()
                .id(5L)
                .numeroCuenta("5734100099")
                .saldo(new BigDecimal("1000.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();

        CatProductMongo prod = CatProductMongo.builder()
                .idProducto("18723")
                .idServicio("3084")
                .servicio("Telcel Amigo Entretenimiento")
                .producto("Amigo Entretenimiento $100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("aguayomar77@gmail.com", null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))
        );

        when(cuentaRepository.findByNumeroCuentaForUpdate("5734100099")).thenReturn(Optional.of(cuenta));
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuario));
        when(catProductMongoRepository.findByIdProducto("18723")).thenReturn(Optional.of(prod));
        when(transaccionPagoRepository.existeTransaccionDuplicadaReciente(any(), any(), any(), any(), any(), any(), any())).thenReturn(false);
        when(transaccionPagoRepository.save(any(TransaccionPago.class))).thenAnswer(inv -> {
            TransaccionPago arg = inv.getArgument(0);
            if (arg.getId() == null) arg.setId(99L);
            return arg;
        });
        when(transaccionPagoRepository.findById(99L)).thenAnswer(inv -> Optional.of(TransaccionPago.builder()
                .id(99L)
                .cuenta(cuenta)
                .idProducto("18723")
                .idServicio("3084")
                .monto(new BigDecimal("100.00"))
                .upc("UPC-TEST")
                .distribuidor("083")
                .estado(EstadoTransaccion.EN_PROCESO)
                .build()));
        when(aesEncryptionUtil.encryptPayload(any())).thenReturn("signed-payload");
        GestoPagoToken tokenMock = new GestoPagoToken();
        tokenMock.setToken("tok");
        when(tokenService.obtenerTokenActivo(any(), any())).thenReturn(Optional.of(tokenMock));

        String longIps = "[163.192.134.186],".repeat(80);
        String xmlRechazo = "<?xml version='1.0' encoding='UTF-8'?><RESPONSE><NUM_AUTORIZACION>-1</NUM_AUTORIZACION>"
                + "<MENSAJE><CODIGO>55</CODIGO><TEXTO>{validationCompleted=false, codigoDispositivo=GPS83-TPV-17, IP=187.140.67.84, isValid=false, validIPS=(83): "
                + longIps + " message=Origen Valido, idDistribuidor=83}</TEXTO></MENSAJE></RESPONSE>";
        when(txClient.sendTx(any(), any(), any(), any())).thenReturn(xmlRechazo);

        ProcesarPagoRequestDto req = ProcesarPagoRequestDto.builder()
                .numeroCuenta("5734100099")
                .idServicio("3084")
                .idProducto("18723")
                .precio(new BigDecimal("100.00"))
                .bandera(true)
                .telefono("4281073036")
                .pin(validOtp)
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> pagoService.procesarPago(req));
        assertFalse(ex.getMessage().contains("163.192.134.186"));
        assertEquals("El servicio no está disponible temporalmente. Intenta de nuevo más tarde.", ex.getMessage());
        assertEquals(new BigDecimal("1000.00"), cuenta.getSaldo());

        ArgumentCaptor<TransaccionPago> txCaptor = ArgumentCaptor.forClass(TransaccionPago.class);
        verify(transaccionPagoRepository, atLeast(2)).save(txCaptor.capture());
        List<TransaccionPago> saves = txCaptor.getAllValues();
        TransaccionPago ultima = saves.get(saves.size() - 1);
        assertEquals(EstadoTransaccion.RECHAZADA, ultima.getEstado());
        assertEquals("55", ultima.getCodigoRespuesta());
        assertNotNull(ultima.getMensajeRespuesta());
        assertTrue(ultima.getMensajeRespuesta().length() <= 180);
        assertFalse(ultima.getMensajeRespuesta().contains("validIPS"));
        assertFalse(ultima.getMensajeRespuesta().contains("IP"));
        verify(emailService, times(1)).enviarComprobantePago(eq("aguayomar77@gmail.com"), any(), argThat(t -> t.getEstado() == EstadoTransaccion.RECHAZADA));
    }

    @Test
    void filtrosCascadaMuestranSoloProveedoresDeCategoriaSeleccionada() {
        CatProductMongo xbox = CatProductMongo.builder()
                .idProducto("501").idServicio("201").servicio("Xbox").producto("Xbox $300")
                .precio(300.0).idCatTipoServicio("11").tipoFront("1").status(ProductStatusEnum.ACTIVE).build();
        CatProductMongo telcel = CatProductMongo.builder()
                .idProducto("406").idServicio("133").servicio("Telcel").producto("Telcel $100")
                .precio(100.0).idCatTipoServicio("2").tipoFront("1").status(ProductStatusEnum.ACTIVE).build();

        when(catProductMongoRepository.findAll()).thenReturn(List.of(xbox, telcel));
        ProductServiceImpl productService = new ProductServiceImpl(productClient, catProductMongoRepository);

        ProductoBusquedaRequestDto filtro = new ProductoBusquedaRequestDto();
        filtro.setIdCatTipoServicio("11");

        CatalogoFiltrosResponseDto resp = productService.obtenerFiltrosCatalogo(filtro);
        assertEquals(1, resp.getProveedores().size());
        assertEquals("Xbox", resp.getProveedores().get(0).getNombre());
        assertEquals(2, resp.getCategorias().size());
        assertEquals(300.0, resp.getPrecioMinimo());
        assertEquals(300.0, resp.getPrecioMaximo());
    }

    @Test
    void procesarCarritoProcesaMultiplesUnidadesYReembolsaFallidas() throws Exception {
        AesEncryptionUtil aesEncryptionUtil = mock(AesEncryptionUtil.class);
        GestoPagoTransactionClient txClient = mock(GestoPagoTransactionClient.class);
        GestoPagoTokenService tokenService = mock(GestoPagoTokenService.class);
        org.springframework.security.crypto.password.PasswordEncoder encoder = new BCryptPasswordEncoder();

        PagoServiceImpl pagoService = new PagoServiceImpl(
                cuentaRepository,
                confirmacionPinRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                emailService,
                encoder,
                aesEncryptionUtil,
                txClient,
                tokenService,
                usuarioRepository
        );
        setPrivateField(pagoService, "apiKey", "test-api-key");
        setPrivateField(pagoService, "defaultUnidad", "083");
        setPrivateField(pagoService, "idDistribuidor", 83);
        setPrivateField(pagoService, "codigoDispositivo", "GPS83-TPV-17");

        TotpUtil totpUtil = new TotpUtil();
        String secret = totpUtil.generarSecretoBase32();
        String validOtp = totpUtil.generarCodigoActual(secret);
        pagoService.setTotpUtil(totpUtil);

        Cliente cliente = Cliente.builder().id(1L).nombre("Omar").correoElectronico("aguayomar77@gmail.com").activo(true).build();
        Usuario usuario = Usuario.builder().id(1L).correo("aguayomar77@gmail.com").activo(true).totpSecret(secret).cliente(cliente).build();
        Cuenta cuenta = Cuenta.builder()
                .id(5L)
                .numeroCuenta("5734100099")
                .saldo(new BigDecimal("1000.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();

        CatProductMongo xbox = CatProductMongo.builder()
                .idProducto("501").idServicio("201").servicio("Xbox").producto("Xbox $200")
                .precio(200.0).idCatTipoServicio("11").status(ProductStatusEnum.ACTIVE).build();
        CatProductMongo telcel = CatProductMongo.builder()
                .idProducto("406").idServicio("133").servicio("Telcel").producto("Telcel $100")
                .precio(100.0).idCatTipoServicio("2").status(ProductStatusEnum.ACTIVE).build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("aguayomar77@gmail.com", null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))
        );

        when(cuentaRepository.findByNumeroCuentaForUpdate("5734100099")).thenReturn(Optional.of(cuenta));
        when(cuentaRepository.findByNumeroCuenta("5734100099")).thenReturn(Optional.of(cuenta));
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuario));
        when(catProductMongoRepository.findByIdProducto("501")).thenReturn(Optional.of(xbox));
        when(catProductMongoRepository.findByIdProducto("406")).thenReturn(Optional.of(telcel));
        when(transaccionPagoRepository.save(any(TransaccionPago.class))).thenAnswer(inv -> {
            TransaccionPago arg = inv.getArgument(0);
            if (arg.getId() == null) arg.setId(System.nanoTime());
            return arg;
        });
        when(aesEncryptionUtil.encryptPayload(any())).thenReturn("signed");
        GestoPagoToken tok = new GestoPagoToken();
        tok.setToken("tok");
        when(tokenService.obtenerTokenActivo(any(), any())).thenReturn(Optional.of(tok));

        String xmlOk = "<RESPONSE><ID_TX>99</ID_TX><NUM_AUTORIZACION>AUTH123</NUM_AUTORIZACION><MENSAJE><CODIGO>01</CODIGO><TEXTO>Exitoso</TEXTO></MENSAJE></RESPONSE>";
        String xmlFail = "<RESPONSE><NUM_AUTORIZACION>-1</NUM_AUTORIZACION><MENSAJE><CODIGO>55</CODIGO><TEXTO>{validIPS=x}</TEXTO></MENSAJE></RESPONSE>";
        when(txClient.sendTx(any(), any(), any(), any())).thenReturn(xmlOk, xmlFail, xmlOk);

        ProcesarCarritoRequestDto batchReq = ProcesarCarritoRequestDto.builder()
                .numeroCuenta("5734100099")
                .pin(validOtp)
                .items(List.of(
                        ItemCarritoPagoDto.builder()
                                .idProducto("501").idServicio("201").precio(new BigDecimal("200.00"))
                                .bandera(false).cantidad(2).build(),
                        ItemCarritoPagoDto.builder()
                                .idProducto("406").idServicio("133").precio(new BigDecimal("100.00"))
                                .bandera(true).telefono("4281073036").cantidad(1).build()
                ))
                .build();

        ResultadoCarritoPagoResponseDto res = pagoService.procesarCarrito(batchReq);
        assertEquals(3, res.getTotalSolicitados());
        assertEquals(2, res.getTotalExitosos());
        assertEquals(1, res.getTotalRechazados());
        assertEquals(0, res.getTotalPendientes());
        assertEquals(0, new BigDecimal("300.00").compareTo(res.getMontoCobrado()));
        assertEquals(0, new BigDecimal("200.00").compareTo(res.getMontoReembolsado()));
        assertEquals(0, new BigDecimal("700.00").compareTo(cuenta.getSaldo()));
        verify(usuarioRepository, times(1)).findByCorreoIgnoreCase("aguayomar77@gmail.com");
    }

    @Test
    void plantillasHtmlDeCorreoRenderizanSinErroresDeFormato() throws Exception {
        org.springframework.mail.javamail.JavaMailSender mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        EmailServiceImpl realEmailService = new EmailServiceImpl(mailSender);
        setPrivateField(realEmailService, "remitente", "noreply@gestopago.mx");
        setPrivateField(realEmailService, "webhookUrl", "https://localhost:65535/invalid-webhook");

        TransaccionPago tx = TransaccionPago.builder()
                .id(1L)
                .nombreProducto("Telcel $100")
                .nombreServicio("Telcel")
                .monto(new BigDecimal("100.00"))
                .upc("UPC123456")
                .numAutorizacion("AUT-01")
                .telefono("4281073036")
                .bandera(true)
                .fechaTransaccion(LocalDateTime.now(ZoneId.of("America/Mexico_City")))
                .build();

        TransaccionPago txRechazada = TransaccionPago.builder()
                .id(2L)
                .nombreProducto("Telcel $100")
                .nombreServicio("Telcel")
                .monto(new BigDecimal("100.00"))
                .upc("UPC123457")
                .estado(EstadoTransaccion.RECHAZADA)
                .codigoRespuesta("55")
                .mensajeRespuesta("validIPS=(83) IP=1.2.3.4")
                .telefono("4281073036")
                .bandera(true)
                .fechaTransaccion(LocalDateTime.now(ZoneId.of("America/Mexico_City")))
                .build();

        DepositoCuenta deposito = DepositoCuenta.builder()
                .id(10L)
                .folio("DEP-20261130095500-1234")
                .numeroCuenta("5734100099")
                .monto(new BigDecimal("1500.00"))
                .saldoAnterior(new BigDecimal("500.00"))
                .saldoNuevo(new BigDecimal("2000.00"))
                .concepto("Fondeo para pruebas")
                .origen("DEPOSITO_DIRECTO")
                .realizadoPor("test@correo.com")
                .fechaDeposito(LocalDateTime.now(ZoneId.of("America/Mexico_City")))
                .build();

        assertDoesNotThrow(() -> realEmailService.enviarPinTransaccion("test@correo.com", "Uriel", "123456", new BigDecimal("100.00"), "Recarga"));
        assertDoesNotThrow(() -> realEmailService.enviarComprobantePago("test@correo.com", "Uriel", tx));
        assertDoesNotThrow(() -> realEmailService.enviarComprobantePago("test@correo.com", "Uriel", txRechazada));
        assertDoesNotThrow(() -> realEmailService.enviarComprobanteDeposito("test@correo.com", "Uriel Aguayo", deposito));
        assertDoesNotThrow(() -> realEmailService.enviarCodigoRecuperacionPassword("test@correo.com", "Uriel", "654321"));
        assertDoesNotThrow(() -> realEmailService.enviarConfirmacionCambioPassword("test@correo.com", "Uriel"));
        verify(mailSender, times(6)).send(any(MimeMessage.class));
    }

    @Test
    void enviarCorreoComprobanteRecuperaClientePorJoinFetchCuandoHayProxyLazy() throws Exception {
        AesEncryptionUtil aesEncryptionUtil = mock(AesEncryptionUtil.class);
        GestoPagoTransactionClient txClient = mock(GestoPagoTransactionClient.class);
        GestoPagoTokenService tokenService = mock(GestoPagoTokenService.class);
        org.springframework.security.crypto.password.PasswordEncoder encoder = new BCryptPasswordEncoder();
        TotpUtil totpUtil = new TotpUtil();
        String secret = totpUtil.generarSecretoBase32();
        String validOtp = totpUtil.generarCodigoActual(secret);

        PagoServiceImpl pagoService = new PagoServiceImpl(
                cuentaRepository,
                confirmacionPinRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                emailService,
                encoder,
                aesEncryptionUtil,
                txClient,
                tokenService,
                usuarioRepository
        );
        pagoService.setTotpUtil(totpUtil);
        setPrivateField(pagoService, "apiKey", "test-api-key");
        setPrivateField(pagoService, "defaultUnidad", "083");
        setPrivateField(pagoService, "idDistribuidor", 83);
        setPrivateField(pagoService, "codigoDispositivo", "GPS83-TPV-17");

        Cliente cliente = Cliente.builder()
                .id(1L)
                .nombre("Omar")
                .apellidoPaterno("Aguayo")
                .correoElectronico("aguayomar77@gmail.com")
                .activo(true)
                .build();
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("aguayomar77@gmail.com")
                .activo(true)
                .totpSecret(secret)
                .cliente(cliente)
                .build();
        Cuenta cuentaConCliente = Cuenta.builder()
                .id(99L)
                .numeroCuenta("5734100099")
                .saldo(new BigDecimal("1000.00"))
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();
        Cuenta cuentaLazy = mock(Cuenta.class);
        when(cuentaLazy.getId()).thenReturn(99L);
        when(cuentaLazy.getNumeroCuenta()).thenReturn("5734100099");
        when(cuentaLazy.getCliente()).thenThrow(new org.hibernate.LazyInitializationException("no Session"));

        CatProductMongo prod = CatProductMongo.builder()
                .idProducto("406")
                .idServicio("133")
                .servicio("Telcel")
                .producto("Amigo Sin Límite $100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("aguayomar77@gmail.com", null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))
        );

        when(cuentaRepository.findByNumeroCuentaForUpdate("5734100099")).thenReturn(Optional.of(cuentaConCliente));
        when(cuentaRepository.findByIdWithCliente(99L)).thenReturn(Optional.of(cuentaConCliente));
        when(usuarioRepository.findByCorreoIgnoreCase("aguayomar77@gmail.com")).thenReturn(Optional.of(usuario));
        when(catProductMongoRepository.findByIdProducto("406")).thenReturn(Optional.of(prod));
        when(transaccionPagoRepository.existeTransaccionDuplicadaReciente(any(), any(), any(), any(), any(), any(), any())).thenReturn(false);
        when(transaccionPagoRepository.save(any(TransaccionPago.class))).thenAnswer(inv -> {
            TransaccionPago arg = inv.getArgument(0);
            if (arg.getId() == null) arg.setId(150L);
            return arg;
        });
        when(transaccionPagoRepository.findById(150L)).thenReturn(Optional.of(TransaccionPago.builder()
                .id(150L)
                .cuenta(cuentaLazy)
                .idProducto("406")
                .idServicio("133")
                .monto(new BigDecimal("100.00"))
                .upc("UPC-LAZY-TEST")
                .distribuidor("083")
                .bandera(true)
                .telefono("4281073036")
                .estado(EstadoTransaccion.EN_PROCESO)
                .build()));
        when(aesEncryptionUtil.encryptPayload(any())).thenReturn("signed");
        GestoPagoToken tokenMock = new GestoPagoToken();
        tokenMock.setToken("tok");
        when(tokenService.obtenerTokenActivo(any(), any())).thenReturn(Optional.of(tokenMock));
        when(txClient.sendTx(any(), any(), any(), any()))
                .thenReturn("<RESPONSE><ID_TX>11</ID_TX><NUM_AUTORIZACION>AUT1</NUM_AUTORIZACION><MENSAJE><CODIGO>01</CODIGO><TEXTO>OK</TEXTO></MENSAJE></RESPONSE>");

        ProcesarPagoRequestDto req = ProcesarPagoRequestDto.builder()
                .numeroCuenta("5734100099")
                .idServicio("133")
                .idProducto("406")
                .precio(new BigDecimal("100.00"))
                .bandera(true)
                .telefono("4281073036")
                .pin(validOtp)
                .build();

        pagoService.procesarPago(req);
        verify(cuentaRepository, atLeastOnce()).findByIdWithCliente(99L);
        verify(emailService, times(1)).enviarComprobantePago(eq("aguayomar77@gmail.com"), contains("Omar Aguayo"), any(TransaccionPago.class));
    }
}
