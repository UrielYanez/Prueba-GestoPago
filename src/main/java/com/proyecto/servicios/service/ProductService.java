package com.proyecto.servicios.service;

import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatalogoFiltrosResponseDto;
import com.proyecto.servicios.model.gestopago.ProductoBusquedaRequestDto;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ProductService {

    List<CatProductJsonDto> getProductListFromMongo();

    PaginatedResponse<CatProductJsonDto> buscarProductosPaginado(ProductoBusquedaRequestDto request);

    CatalogoFiltrosResponseDto obtenerFiltrosCatalogo();

    CatalogoFiltrosResponseDto obtenerFiltrosCatalogo(ProductoBusquedaRequestDto filtro);

    Optional<CatProductJsonDto> getProductById(String idProducto);

    Map<String, CatProductJsonDto> getProductsByIds(Collection<String> idProductos);

    List<CatProductJsonDto> getProductsByServicio(String idServicio);

    List<CatProductJsonDto> fetchProductListFromApi();

    void syncProductsToMongo();

    boolean hasProductsInMongo();
}
