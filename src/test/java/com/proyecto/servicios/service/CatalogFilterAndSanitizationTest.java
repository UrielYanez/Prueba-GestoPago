package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatalogoFiltrosResponseDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.gestopago.ProductoBusquedaRequestDto;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.service.Impl.ProductServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogFilterAndSanitizationTest {

    @Mock
    private GestoPagoProductClient client;

    @Mock
    private CatProductMongoRepository mongoRepository;

    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(client, mongoRepository);

        CatProductMongo recargaTelcel = CatProductMongo.builder()
                .idProducto("406")
                .idServicio("133")
                .servicio("Telcel")
                .producto("Telcel 100")
                .precio(100.0)
                .idCatTipoServicio("2")
                .tipoFront("1")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        CatProductMongo giftAmazon = CatProductMongo.builder()
                .idProducto("900")
                .idServicio("55")
                .servicio("Amazon")
                .producto("Amazon Gift Card $300")
                .precio(300.0)
                .idCatTipoServicio("10")
                .tipoFront("1")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        CatProductMongo servicioCfe = CatProductMongo.builder()
                .idProducto("512")
                .idServicio("22")
                .servicio("CFE")
                .producto("CFE Recibo Luz")
                .precio(0.0)
                .idCatTipoServicio("5")
                .tipoFront("2")
                .status(ProductStatusEnum.ACTIVE)
                .build();

        CatProductMongo inactivo = CatProductMongo.builder()
                .idProducto("999")
                .idServicio("1")
                .servicio("Test")
                .producto("Oculto")
                .precio(50.0)
                .idCatTipoServicio("1")
                .tipoFront("1")
                .status(ProductStatusEnum.INACTIVE)
                .build();

        when(mongoRepository.findAll()).thenReturn(List.of(recargaTelcel, giftAmazon, servicioCfe, inactivo));
    }

    @Test
    void filtrosPorTipoRangoPrecioYMontoAbierto() {
        ProductoBusquedaRequestDto reqRango = ProductoBusquedaRequestDto.builder()
                .precioMin(50.0)
                .precioMax(200.0)
                .build();
        PaginatedResponse<CatProductJsonDto> resRango = productService.buscarProductosPaginado(reqRango);
        assertEquals(1, resRango.getTotalElementos());
        assertEquals("406", resRango.getContenido().get(0).getIdProducto());

        ProductoBusquedaRequestDto reqGift = ProductoBusquedaRequestDto.builder()
                .tipoOperacion("GIFTCARD")
                .build();
        PaginatedResponse<CatProductJsonDto> resGift = productService.buscarProductosPaginado(reqGift);
        assertEquals(1, resGift.getTotalElementos());
        assertEquals("900", resGift.getContenido().get(0).getIdProducto());

        ProductoBusquedaRequestDto reqAbierto = ProductoBusquedaRequestDto.builder()
                .soloMontoAbierto(true)
                .build();
        PaginatedResponse<CatProductJsonDto> resAbierto = productService.buscarProductosPaginado(reqAbierto);
        assertEquals(1, resAbierto.getTotalElementos());
        assertEquals("512", resAbierto.getContenido().get(0).getIdProducto());
    }

    @Test
    void obtenerFiltrosExcluyeInactivosYMapeaCategorias() {
        CatalogoFiltrosResponseDto filtros = productService.obtenerFiltrosCatalogo();
        assertEquals(3, filtros.getCategorias().size());
        assertEquals(3, filtros.getProveedores().size());
        assertEquals(100.0, filtros.getPrecioMinimo());
        assertEquals(300.0, filtros.getPrecioMaximo());
    }
}
