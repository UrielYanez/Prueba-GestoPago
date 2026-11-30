package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoTransactionClient;
import com.proyecto.servicios.controller.CarritoController;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.CarritoItem;
import com.proyecto.servicios.entity.postgres.Usuario;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.CarritoActualizarItemRequestDto;
import com.proyecto.servicios.model.CarritoAgregarRequestDto;
import com.proyecto.servicios.model.CarritoEliminarRequestDto;
import com.proyecto.servicios.model.CarritoResponseDto;
import com.proyecto.servicios.model.CarritoSeleccionarTodosRequestDto;
import com.proyecto.servicios.model.ItemCarritoPagoDto;
import com.proyecto.servicios.model.ProcesarCarritoRequestDto;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.CarritoItemRepository;
import com.proyecto.servicios.repositorys.postgres.ConfirmacionPinRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.Impl.CarritoServiceImpl;
import com.proyecto.servicios.service.Impl.PagoServiceImpl;
import com.proyecto.servicios.util.AesEncryptionUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CarritoServiceTest {

    @Mock
    private CarritoItemRepository carritoItemRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ProductService productService;

    private CarritoServiceImpl carritoService;
    private Usuario usuario;
    private CatProductJsonDto prodTelcel;
    private CatProductJsonDto prodXbox;
    private CatProductJsonDto prodCfe;

    @BeforeEach
    void setUp() {
        carritoService = new CarritoServiceImpl(carritoItemRepository, usuarioRepository, productService);
        usuario = Usuario.builder()
                .id(7L)
                .correo("cliente@gestopago.mx")
                .activo(true)
                .build();
        prodTelcel = CatProductJsonDto.builder()
                .idProducto("406")
                .idServicio("133")
                .servicio("Telcel")
                .producto("Recarga $100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .tipoOperacionSugerido("RECARGA")
                .status(ProductStatusEnum.ACTIVE)
                .build();
        prodXbox = CatProductJsonDto.builder()
                .idProducto("501")
                .idServicio("201")
                .servicio("Xbox")
                .producto("Xbox $300")
                .precio(300.0)
                .idCatTipoServicio("11")
                .tipoOperacionSugerido("GIFTCARD")
                .status(ProductStatusEnum.ACTIVE)
                .build();
        prodCfe = CatProductJsonDto.builder()
                .idProducto("701")
                .idServicio("301")
                .servicio("CFE")
                .producto("CFE Recibo")
                .precio(0.0)
                .idCatTipoServicio("5")
                .tipoFront("2")
                .tipoOperacionSugerido("PAGO_SERVICIO")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "cliente@gestopago.mx",
                        "N/A",
                        List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"))
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void agregarItemSumaHastaTopeDiezEnGiftCardYCalculaTotalesSeleccionados() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));
        when(productService.getProductById("501")).thenReturn(Optional.of(prodXbox));

        CarritoItem existente = CarritoItem.builder()
                .id(1L)
                .usuario(usuario)
                .idProducto("501")
                .cantidad(8)
                .seleccionado(false)
                .build();
        when(carritoItemRepository.findByUsuarioIdAndIdProducto(7L, "501")).thenReturn(Optional.of(existente));
        when(carritoItemRepository.save(any(CarritoItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L)).thenReturn(List.of(existente));
        when(productService.getProductsByIds(List.of("501"))).thenReturn(Map.of("501", prodXbox));

        CarritoResponseDto resp = carritoService.agregarItem(
                CarritoAgregarRequestDto.builder().idProducto("501").cantidad(5).build()
        );

        assertEquals(10, existente.getCantidad());
        assertTrue(existente.getSeleccionado());
        assertEquals(1, resp.getTotalItemsCount());
        assertEquals(10, resp.getTotalUnitsCount());
        assertEquals(10, resp.getSelectedUnitsCount());
        assertEquals(new BigDecimal("3000.00"), resp.getSelectedTotal());
    }

    @Test
    void recargaYPagoServicioSeLimitanAUnaUnidadYNormalizanRegistrosPrevios() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));
        when(productService.getProductById("406")).thenReturn(Optional.of(prodTelcel));
        when(productService.getProductById("701")).thenReturn(Optional.of(prodCfe));

        CarritoItem recargaExistente = CarritoItem.builder()
                .id(1L)
                .usuario(usuario)
                .idProducto("406")
                .cantidad(2)
                .seleccionado(true)
                .build();
        CarritoItem servicioExistente = CarritoItem.builder()
                .id(2L)
                .usuario(usuario)
                .idProducto("701")
                .cantidad(1)
                .seleccionado(true)
                .build();

        when(carritoItemRepository.findByUsuarioIdAndIdProducto(7L, "406")).thenReturn(Optional.of(recargaExistente));
        when(carritoItemRepository.findByUsuarioIdAndIdProducto(7L, "701")).thenReturn(Optional.of(servicioExistente));
        when(carritoItemRepository.save(any(CarritoItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L))
                .thenReturn(List.of(recargaExistente, servicioExistente));
        when(productService.getProductsByIds(List.of("406", "701")))
                .thenReturn(Map.of("406", prodTelcel, "701", prodCfe));

        CarritoResponseDto respAgregar = carritoService.agregarItem(
                CarritoAgregarRequestDto.builder().idProducto("406").cantidad(3).build()
        );
        assertEquals(1, recargaExistente.getCantidad());
        assertEquals(1, respAgregar.getItems().get(0).getQuantity());

        CarritoResponseDto respActualizar = carritoService.actualizarItem(
                CarritoActualizarItemRequestDto.builder().idProducto("701").cantidad(4).build()
        );
        assertEquals(1, servicioExistente.getCantidad());
        assertEquals(1, respActualizar.getItems().get(1).getQuantity());
    }

    @Test
    void procesarCarritoRechazaRecargaConCantidadMayorAUno() {
        CatProductMongoRepository catRepo = mock(CatProductMongoRepository.class);
        PagoServiceImpl pagoService = new PagoServiceImpl(
                mock(CuentaRepository.class),
                mock(ConfirmacionPinRepository.class),
                mock(TransaccionPagoRepository.class),
                catRepo,
                mock(EmailService.class),
                mock(PasswordEncoder.class),
                mock(AesEncryptionUtil.class),
                mock(GestoPagoTransactionClient.class),
                mock(GestoPagoTokenService.class),
                usuarioRepository
        );
        CatProductMongo telcelMongo = CatProductMongo.builder()
                .idProducto("406")
                .idServicio("133")
                .servicio("Telcel")
                .producto("Recarga $100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .status(ProductStatusEnum.ACTIVE)
                .build();
        when(catRepo.findByIdProducto("406")).thenReturn(Optional.of(telcelMongo));

        ProcesarCarritoRequestDto req = ProcesarCarritoRequestDto.builder()
                .numeroCuenta("5734100099")
                .pin("123456")
                .items(List.of(
                        ItemCarritoPagoDto.builder()
                                .idProducto("406")
                                .idServicio("133")
                                .precio(new BigDecimal("100.00"))
                                .bandera(true)
                                .telefono("4281073036")
                                .cantidad(2)
                                .build()
                ))
                .build();

        assertThrows(BusinessRuleException.class, () -> pagoService.procesarCarrito(req));
    }

    @Test
    void actualizarItemPermiteDeseleccionarYCalcularParcial() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));

        CarritoItem itemA = CarritoItem.builder().id(1L).usuario(usuario).idProducto("406").cantidad(1).seleccionado(true).build();
        CarritoItem itemB = CarritoItem.builder().id(2L).usuario(usuario).idProducto("501").cantidad(2).seleccionado(true).build();

        when(carritoItemRepository.findByUsuarioIdAndIdProducto(7L, "406")).thenReturn(Optional.of(itemA));
        when(carritoItemRepository.save(any(CarritoItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L)).thenReturn(List.of(itemA, itemB));
        when(productService.getProductsByIds(List.of("406", "501"))).thenReturn(Map.of("406", prodTelcel, "501", prodXbox));

        CarritoResponseDto resp = carritoService.actualizarItem(
                CarritoActualizarItemRequestDto.builder()
                        .idProducto("406")
                        .seleccionado(false)
                        .build()
        );

        assertFalse(itemA.getSeleccionado());
        assertEquals(2, resp.getTotalItemsCount());
        assertEquals(3, resp.getTotalUnitsCount());
        assertEquals(2, resp.getSelectedUnitsCount());
        assertEquals(new BigDecimal("600.00"), resp.getSelectedTotal());
    }

    @Test
    void actualizarItemConCantidadCeroEliminaProducto() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));
        CarritoItem itemA = CarritoItem.builder().id(1L).usuario(usuario).idProducto("406").cantidad(1).seleccionado(true).build();
        when(carritoItemRepository.findByUsuarioIdAndIdProducto(7L, "406")).thenReturn(Optional.of(itemA));
        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L)).thenReturn(List.of());

        CarritoResponseDto resp = carritoService.actualizarItem(
                CarritoActualizarItemRequestDto.builder().idProducto("406").cantidad(0).build()
        );

        verify(carritoItemRepository).deleteByUsuarioIdAndIdProductoIn(7L, List.of("406"));
        assertTrue(resp.getItems().isEmpty());
    }

    @Test
    void obtenerMiCarritoLimpiaProductosInactivosOHuerfanosDeCatalogo() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));

        CarritoItem activo = CarritoItem.builder().id(1L).usuario(usuario).idProducto("406").cantidad(1).seleccionado(true).build();
        CarritoItem inactivo = CarritoItem.builder().id(2L).usuario(usuario).idProducto("999").cantidad(1).seleccionado(true).build();
        CatProductJsonDto prodInactivo = CatProductJsonDto.builder()
                .idProducto("999").idServicio("99").servicio("Old").producto("Descontinuado")
                .precio(50.0).status(ProductStatusEnum.INACTIVE).build();

        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L)).thenReturn(List.of(activo, inactivo));
        when(productService.getProductsByIds(List.of("406", "999")))
                .thenReturn(Map.of("406", prodTelcel, "999", prodInactivo));

        CarritoResponseDto resp = carritoService.obtenerMiCarrito();

        verify(carritoItemRepository).deleteByUsuarioIdAndIdProductoIn(7L, List.of("999"));
        assertEquals(1, resp.getTotalItemsCount());
        assertEquals("406", resp.getItems().get(0).getProduct().getIdProducto());
    }

    @Test
    void seleccionarTodosEliminarYVaciarOperanSoloSobreUsuarioAutenticado() {
        when(usuarioRepository.findByCorreo("cliente@gestopago.mx")).thenReturn(Optional.of(usuario));
        CarritoItem itemA = CarritoItem.builder().id(1L).usuario(usuario).idProducto("406").cantidad(1).seleccionado(true).build();
        when(carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(7L)).thenReturn(List.of(itemA));
        when(productService.getProductsByIds(List.of("406"))).thenReturn(Map.of("406", prodTelcel));

        CarritoResponseDto desmarcado = carritoService.seleccionarTodos(new CarritoSeleccionarTodosRequestDto(false));
        assertEquals(0, desmarcado.getSelectedUnitsCount());
        assertEquals(new BigDecimal("0.00"), desmarcado.getSelectedTotal());

        carritoService.eliminarItems(CarritoEliminarRequestDto.builder().idProducto("406").build());
        verify(carritoItemRepository).deleteByUsuarioIdAndIdProductoIn(eq(7L), argThat(ids -> ids.contains("406")));

        assertThrows(BusinessRuleException.class, () ->
                carritoService.eliminarItems(new CarritoEliminarRequestDto()));

        CarritoResponseDto vacio = carritoService.vaciarCarrito();
        verify(carritoItemRepository).deleteByUsuarioId(7L);
        assertEquals(0, vacio.getTotalItemsCount());
    }

    @Test
    void usuarioSinAutenticacionEsRechazado() {
        SecurityContextHolder.clearContext();
        assertThrows(UnauthorizedOperationException.class, () -> carritoService.obtenerMiCarrito());
    }

    @Test
    void carritoControllerNoUsaPathVariableNiRequestParam() {
        for (Method method : CarritoController.class.getDeclaredMethods()) {
            for (Parameter parameter : method.getParameters()) {
                assertFalse(parameter.isAnnotationPresent(PathVariable.class),
                        "Prohibido @PathVariable en " + method.getName());
                assertFalse(parameter.isAnnotationPresent(RequestParam.class),
                        "Prohibido @RequestParam en " + method.getName());
            }
        }
    }
}
