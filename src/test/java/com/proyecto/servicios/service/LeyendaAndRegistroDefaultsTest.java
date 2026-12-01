package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoTransactionClient;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.model.ClienteRegistroDto;
import com.proyecto.servicios.model.ClienteResponseDto;
import com.proyecto.servicios.model.ComprobantePagoResponseDto;
import com.proyecto.servicios.model.HistorialPagosRequestDto;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.ConfirmacionPinRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.Impl.ClienteServiceImpl;
import com.proyecto.servicios.service.Impl.EmailServiceImpl;
import com.proyecto.servicios.service.Impl.PagoServiceImpl;
import com.proyecto.servicios.util.AesEncryptionUtil;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeyendaAndRegistroDefaultsTest {

    @Mock private JavaMailSender mailSender;
    @Mock private ClienteRepository clienteRepository;
    @Mock private CuentaRepository cuentaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private CodigoPostalService codigoPostalService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ConfirmacionPinRepository confirmacionPinRepository;
    @Mock private TransaccionPagoRepository transaccionPagoRepository;
    @Mock private CatProductMongoRepository catProductMongoRepository;
    @Mock private EmailService emailService;
    @Mock private AesEncryptionUtil aesEncryptionUtil;
    @Mock private GestoPagoTransactionClient transactionClient;
    @Mock private GestoPagoTokenService gestoPagoTokenService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void enviarComprobantePagoIncluyeLeyendaProductoEscapadaEnHtml() throws Exception {
        EmailServiceImpl service = new EmailServiceImpl(mailSender);
        ReflectionTestUtils.setField(service, "remitente", "noreply@gestopago.mx");

        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        Cliente cliente = Cliente.builder()
                .nombre("Uriel")
                .apellidoPaterno("Aguayo")
                .correoElectronico("uriel@gmail.com")
                .build();
        Cuenta cuenta = Cuenta.builder()
                .numeroCuenta("5734100099")
                .saldo(new BigDecimal("1200.00"))
                .cliente(cliente)
                .build();
        TransaccionPago tx = TransaccionPago.builder()
                .id(77L)
                .cuenta(cuenta)
                .idServicio("133")
                .idProducto("406")
                .nombreServicio("Telcel")
                .nombreProducto("Amigo Sin Límite $100")
                .bandera(true)
                .telefono("4281073036")
                .monto(new BigDecimal("100.00"))
                .upc("UPC1234567890")
                .codigoRespuesta("01")
                .estado(EstadoTransaccion.EXITOSA)
                .leyendaProducto("Para dudas llama al *264 <soporte@telcel>.")
                .fechaTransaccion(LocalDateTime.of(2026, 11, 30, 12, 0))
                .build();

        service.enviarComprobantePago("uriel@gmail.com", "Uriel Aguayo", tx);

        verify(mailSender).send(mimeMessage);
        String html = extraerHtml(mimeMessage);
        assertTrue(html.contains("Leyenda e instrucciones del producto"));
        assertTrue(html.contains("Para dudas llama al *264 &lt;soporte@telcel&gt;."));
    }

    @Test
    void registrarClienteAsignaNacionalidadYPaisMexicoCuandoSeOmiten() {
        ClienteServiceImpl service = new ClienteServiceImpl(
                clienteRepository, cuentaRepository, usuarioRepository, codigoPostalService, passwordEncoder
        );
        when(clienteRepository.findByCurp(anyString())).thenReturn(Optional.empty());
        when(clienteRepository.findByRfc(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.findByCorreoIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(clienteRepository.findByCorreoElectronicoIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(inv -> {
            Cliente c = inv.getArgument(0);
            c.setId(10L);
            return c;
        });
        when(cuentaRepository.findByNumeroCuenta(anyString())).thenReturn(Optional.empty());

        ClienteRegistroDto dto = new ClienteRegistroDto();
        dto.setNombre("Carlos");
        dto.setApellidoPaterno("Mendoza");
        dto.setApellidoMaterno("López");
        dto.setFechaNacimiento(LocalDate.of(1998, 4, 10));
        dto.setCurp("MELC980410HDFRRN01");
        dto.setRfc("MELC980410AA1");
        dto.setSexo(SexoEnum.MASCULINO);
        dto.setEstadoCivil(EstadoCivilEnum.SOLTERO);
        dto.setCorreoElectronico("carlos@gmail.com");
        dto.setPassword("Password1!");
        dto.setTelefonoMovil("5512345678");
        dto.setCalle("Av. Reforma");
        dto.setNumeroExterior("100");
        dto.setCodigoPostal("03100");
        dto.setColonia("Del Valle");
        dto.setMunicipio("Benito Juárez");
        dto.setEstado("Ciudad de México");
        dto.setOcupacion("Estudiante");
        dto.setEmpresa("UNAM");
        dto.setIngresoMensual(new BigDecimal("10000"));

        ClienteResponseDto resp = service.registrarCliente(dto);
        ArgumentCaptor<Cliente> clienteCaptor = ArgumentCaptor.forClass(Cliente.class);
        verify(clienteRepository).save(clienteCaptor.capture());
        assertEquals(NacionalidadEnum.MEXICANA, resp.getNacionalidad());
        assertEquals(PaisEnum.MEXICO, clienteCaptor.getValue().getDomicilio().getPais());
    }

    @Test
    void consultarHistorialIncluyeLeyendaConRespaldoEnCatalogoMongo() {
        PagoServiceImpl pagoService = new PagoServiceImpl(
                cuentaRepository,
                confirmacionPinRepository,
                transaccionPagoRepository,
                catProductMongoRepository,
                emailService,
                passwordEncoder,
                aesEncryptionUtil,
                transactionClient,
                gestoPagoTokenService,
                usuarioRepository
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "uriel@gmail.com",
                        "N/A",
                        List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"))
                )
        );

        Cliente cliente = Cliente.builder().id(1L).nombre("Uriel").correoElectronico("uriel@gmail.com").activo(true).build();
        Cuenta cuenta = Cuenta.builder().id(1L).numeroCuenta("5734100099").saldo(BigDecimal.TEN).estatus(EstatusCuenta.ACTIVA).cliente(cliente).build();
        TransaccionPago txSinLeyenda = TransaccionPago.builder()
                .id(15L)
                .cuenta(cuenta)
                .idServicio("201")
                .idProducto("501")
                .nombreServicio("Xbox")
                .nombreProducto("Game Pass")
                .bandera(false)
                .monto(new BigDecimal("300.00"))
                .upc("UPC-HIST-15")
                .estado(EstadoTransaccion.EXITOSA)
                .fechaTransaccion(LocalDateTime.now())
                .build();

        when(transaccionPagoRepository.findHistorialPorCorreoCliente(
                eq("uriel@gmail.com"), isNull(), eq(EstadoTransaccion.EXITOSA), any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(txSinLeyenda)));
        when(catProductMongoRepository.findByIdProducto("501")).thenReturn(Optional.of(
                CatProductMongo.builder()
                        .idProducto("501")
                        .legend("Canjea tu PIN en microsoft.com/redeem")
                        .build()
        ));

        HistorialPagosRequestDto req = HistorialPagosRequestDto.builder().page(0).size(10).build();
        PaginatedResponse<ComprobantePagoResponseDto> page = pagoService.consultarHistorialExitoso(req);

        assertEquals(1, page.getContenido().size());
        assertEquals("Canjea tu PIN en microsoft.com/redeem", page.getContenido().get(0).getLeyendaProducto());
    }

    private String extraerHtml(MimeMessage message) throws Exception {
        Object content = message.getContent();
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                Object partContent = multipart.getBodyPart(i).getContent();
                if (partContent instanceof Multipart nested) {
                    for (int j = 0; j < nested.getCount(); j++) {
                        Object nestedContent = nested.getBodyPart(j).getContent();
                        if (nestedContent instanceof String s) {
                            return s;
                        }
                    }
                } else if (partContent instanceof String s) {
                    return s;
                }
            }
        }
        return String.valueOf(content);
    }
}
