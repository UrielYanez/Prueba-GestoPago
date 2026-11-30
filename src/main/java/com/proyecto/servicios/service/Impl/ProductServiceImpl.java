package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.CatalogoFiltrosResponseDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.gestopago.ProductoBusquedaRequestDto;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.service.ProductService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ProductServiceImpl implements ProductService {

    private static final Set<String> CATEGORIAS_RECARGA = Set.of("1", "2", "3", "4", "6", "12", "13", "17");
    private static final Set<String> CATEGORIAS_GIFTCARD = Set.of("10", "11");
    private static final String URL_IMAGEN_SERVICIO = "https://gestopago.portalventas.net/sistema/images/gestopago/servicios/%s.png";
    private static final String URL_IMAGEN_AYUDA = "https://gestopago.portalventas.net/sistema/images/gestopago/referencias/%s.jpg";

    private final GestoPagoProductClient client;
    private final CatProductMongoRepository mongoRepository;

    public ProductServiceImpl(GestoPagoProductClient client, CatProductMongoRepository mongoRepository) {
        this.client = client;
        this.mongoRepository = mongoRepository;
    }

    @Override
    public boolean hasProductsInMongo() {
        return mongoRepository.count() > 0;
    }

    @Override
    public List<CatProductJsonDto> getProductListFromMongo() {
        return mongoRepository.findAll().stream()
                .map(this::mapToDto)
                .toList();
    }

    @Override
    public PaginatedResponse<CatProductJsonDto> buscarProductosPaginado(ProductoBusquedaRequestDto request) {
        List<CatProductJsonDto> todos = getProductListFromMongo();
        ProductoBusquedaRequestDto filtro = request != null ? request : new ProductoBusquedaRequestDto();
        boolean esAdmin = esAdministradorActual();
        boolean incluirInactivos = esAdmin && Boolean.TRUE.equals(filtro.getIncluirInactivos());

        Comparator<CatProductJsonDto> comparador = resolverComparador(filtro.getOrdenarPor());

        List<CatProductJsonDto> filtrados = todos.stream()
                .filter(p -> coincideEstadoAdmin(p, filtro.getEstado(), esAdmin, incluirInactivos))
                .filter(p -> coincideCategoria(p, filtro.getIdCatTipoServicio()))
                .filter(p -> coincideServicio(p, filtro.getIdServicio()))
                .filter(p -> coincideProveedor(p, filtro.getProveedor()))
                .filter(p -> coincideTipoOperacion(p, filtro.getTipoOperacion()))
                .filter(p -> coincideMontoAbierto(p, filtro.getSoloMontoAbierto()))
                .filter(p -> coincideRangoPrecio(p, filtro.getPrecioMin(), filtro.getPrecioMax()))
                .filter(p -> coincideBusqueda(p, filtro.getBusqueda()))
                .sorted(comparador)
                .toList();

        int page = (filtro.getPage() != null && filtro.getPage() >= 0) ? filtro.getPage() : 0;
        int size = (filtro.getSize() != null && filtro.getSize() > 0) ? filtro.getSize() : 20;
        int totalElements = filtrados.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);

        int fromIndex = Math.min(page * size, totalElements);
        int toIndex = Math.min(fromIndex + size, totalElements);
        List<CatProductJsonDto> paginaContenido = filtrados.subList(fromIndex, toIndex);

        return PaginatedResponse.<CatProductJsonDto>builder()
                .contenido(paginaContenido)
                .paginaActual(page)
                .tamanoPagina(size)
                .totalElementos(totalElements)
                .totalPaginas(totalPages)
                .esPrimera(page == 0)
                .esUltima(totalPages == 0 || page >= totalPages - 1)
                .build();
    }

    @Override
    public CatalogoFiltrosResponseDto obtenerFiltrosCatalogo() {
        return obtenerFiltrosCatalogo(null);
    }

    @Override
    public CatalogoFiltrosResponseDto obtenerFiltrosCatalogo(ProductoBusquedaRequestDto request) {
        ProductoBusquedaRequestDto filtro = request != null ? request : new ProductoBusquedaRequestDto();
        boolean incluirInactivos = esAdministradorActual() && Boolean.TRUE.equals(filtro.getIncluirInactivos());
        List<CatProductJsonDto> activos = getProductListFromMongo().stream()
                .filter(p -> incluirInactivos || p.getStatus() == null || p.getStatus() == ProductStatusEnum.ACTIVE)
                .toList();

        List<CatProductJsonDto> paraCategorias = activos.stream()
                .filter(p -> coincideTipoOperacion(p, filtro.getTipoOperacion()))
                .filter(p -> coincideServicio(p, filtro.getIdServicio()))
                .filter(p -> coincideProveedor(p, filtro.getProveedor()))
                .filter(p -> coincideMontoAbierto(p, filtro.getSoloMontoAbierto()))
                .filter(p -> coincideBusqueda(p, filtro.getBusqueda()))
                .toList();

        List<CatProductJsonDto> paraProveedores = activos.stream()
                .filter(p -> coincideTipoOperacion(p, filtro.getTipoOperacion()))
                .filter(p -> coincideCategoria(p, filtro.getIdCatTipoServicio()))
                .filter(p -> coincideServicio(p, filtro.getIdServicio()))
                .filter(p -> coincideMontoAbierto(p, filtro.getSoloMontoAbierto()))
                .filter(p -> coincideBusqueda(p, filtro.getBusqueda()))
                .toList();

        List<CatProductJsonDto> paraPrecios = activos.stream()
                .filter(p -> coincideTipoOperacion(p, filtro.getTipoOperacion()))
                .filter(p -> coincideCategoria(p, filtro.getIdCatTipoServicio()))
                .filter(p -> coincideServicio(p, filtro.getIdServicio()))
                .filter(p -> coincideProveedor(p, filtro.getProveedor()))
                .filter(p -> coincideMontoAbierto(p, filtro.getSoloMontoAbierto()))
                .filter(p -> coincideBusqueda(p, filtro.getBusqueda()))
                .toList();

        Map<String, CatalogoFiltrosResponseDto.CategoriaItem> categoriasMap = new LinkedHashMap<>();
        Map<String, CatalogoFiltrosResponseDto.ProveedorItem> proveedoresMap = new LinkedHashMap<>();

        double min = Double.MAX_VALUE;
        double max = 0.0;

        for (CatProductJsonDto p : paraCategorias) {
            if (p.getIdCatTipoServicio() != null && !p.getIdCatTipoServicio().isBlank()) {
                String idCat = p.getIdCatTipoServicio().trim();
                categoriasMap.compute(idCat, (k, existing) -> existing == null
                        ? CatalogoFiltrosResponseDto.CategoriaItem.builder()
                        .idCatTipoServicio(idCat)
                        .nombre(resolverNombreCategoria(idCat))
                        .total(1)
                        .build()
                        : CatalogoFiltrosResponseDto.CategoriaItem.builder()
                        .idCatTipoServicio(idCat)
                        .nombre(existing.getNombre())
                        .total(existing.getTotal() + 1)
                        .build());
            }
        }

        for (CatProductJsonDto p : paraProveedores) {
            if (p.getServicio() != null && !p.getServicio().isBlank()) {
                String nombreServ = p.getServicio().trim();
                String key = nombreServ.toLowerCase(Locale.ROOT);
                proveedoresMap.compute(key, (k, existing) -> existing == null
                        ? CatalogoFiltrosResponseDto.ProveedorItem.builder()
                        .idServicio(p.getIdServicio())
                        .nombre(nombreServ)
                        .total(1)
                        .build()
                        : CatalogoFiltrosResponseDto.ProveedorItem.builder()
                        .idServicio(existing.getIdServicio())
                        .nombre(existing.getNombre())
                        .total(existing.getTotal() + 1)
                        .build());
            }
        }

        for (CatProductJsonDto p : paraPrecios) {
            if (p.getPrecio() != null && p.getPrecio() > 0 && !"2".equals(p.getTipoFront())) {
                min = Math.min(min, p.getPrecio());
                max = Math.max(max, p.getPrecio());
            }
        }

        List<CatalogoFiltrosResponseDto.CategoriaItem> categorias = categoriasMap.values().stream()
                .sorted(Comparator.comparing(CatalogoFiltrosResponseDto.CategoriaItem::getNombre, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());

        List<CatalogoFiltrosResponseDto.ProveedorItem> proveedores = proveedoresMap.values().stream()
                .sorted(Comparator.comparing(CatalogoFiltrosResponseDto.ProveedorItem::getNombre, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());

        return CatalogoFiltrosResponseDto.builder()
                .categorias(categorias)
                .proveedores(proveedores)
                .tiposOperacion(List.of("RECARGA", "GIFTCARD", "PAGO_SERVICIO"))
                .precioMinimo(min == Double.MAX_VALUE ? 0.0 : min)
                .precioMaximo(max)
                .build();
    }

    private Comparator<CatProductJsonDto> resolverComparador(String ordenarPor) {
        if (ordenarPor == null || ordenarPor.isBlank()) {
            return Comparator.comparing(p -> safeStr(p.getProducto()), String.CASE_INSENSITIVE_ORDER);
        }
        return switch (ordenarPor.trim().toUpperCase(Locale.ROOT)) {
            case "PRECIO_ASC" -> Comparator.comparing(
                    (CatProductJsonDto p) -> p.getPrecio() != null ? p.getPrecio() : 0.0
            ).thenComparing(p -> safeStr(p.getProducto()), String.CASE_INSENSITIVE_ORDER);
            case "PRECIO_DESC" -> Comparator.comparing(
                    (CatProductJsonDto p) -> p.getPrecio() != null ? p.getPrecio() : 0.0,
                    Comparator.reverseOrder()
            ).thenComparing(p -> safeStr(p.getProducto()), String.CASE_INSENSITIVE_ORDER);
            case "PROVEEDOR_ASC" -> Comparator.comparing(
                    (CatProductJsonDto p) -> safeStr(p.getServicio()),
                    String.CASE_INSENSITIVE_ORDER
            ).thenComparing(p -> safeStr(p.getProducto()), String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(p -> safeStr(p.getProducto()), String.CASE_INSENSITIVE_ORDER);
        };
    }

    private boolean coincideEstadoAdmin(CatProductJsonDto p, String estadoFiltro, boolean esAdmin, boolean incluirInactivos) {
        ProductStatusEnum prodStatus = p.getStatus() != null ? p.getStatus() : ProductStatusEnum.ACTIVE;
        if (!esAdmin) {
            return prodStatus == ProductStatusEnum.ACTIVE;
        }
        if (estadoFiltro != null && !estadoFiltro.isBlank() && !"TODOS".equalsIgnoreCase(estadoFiltro.trim())) {
            try {
                ProductStatusEnum esperado = ProductStatusEnum.valueOf(estadoFiltro.trim().toUpperCase(Locale.ROOT));
                return prodStatus == esperado;
            } catch (IllegalArgumentException ignored) {
                return true;
            }
        }
        return incluirInactivos || prodStatus == ProductStatusEnum.ACTIVE;
    }

    private String safeStr(String value) {
        return value != null ? value : "";
    }

    private boolean coincideCategoria(CatProductJsonDto p, String idCatTipoServicio) {
        if (idCatTipoServicio == null || idCatTipoServicio.isBlank()) {
            return true;
        }
        return idCatTipoServicio.trim().equals(p.getIdCatTipoServicio());
    }

    private boolean coincideServicio(CatProductJsonDto p, String idServicio) {
        if (idServicio == null || idServicio.isBlank()) {
            return true;
        }
        return idServicio.trim().equals(p.getIdServicio());
    }

    private boolean coincideProveedor(CatProductJsonDto p, String proveedor) {
        if (proveedor == null || proveedor.isBlank()) {
            return true;
        }
        return p.getServicio() != null && p.getServicio().trim().equalsIgnoreCase(proveedor.trim());
    }

    private boolean coincideTipoOperacion(CatProductJsonDto p, String tipoOperacion) {
        if (tipoOperacion == null || tipoOperacion.isBlank()) {
            return true;
        }
        String filtroTipo = tipoOperacion.trim().toUpperCase(Locale.ROOT);
        String prodTipo = resolverTipoOperacionSugerido(p.getIdCatTipoServicio(), p.getTipoFront());
        if ("GIFTCARD".equals(filtroTipo) || "COMPRA_PIN".equals(filtroTipo)) {
            return "GIFTCARD".equals(prodTipo);
        }
        return filtroTipo.equals(prodTipo);
    }

    private boolean coincideMontoAbierto(CatProductJsonDto p, Boolean soloMontoAbierto) {
        if (!Boolean.TRUE.equals(soloMontoAbierto)) {
            return true;
        }
        return "2".equals(p.getTipoFront()) || p.getPrecio() == null || Double.compare(p.getPrecio(), 0.0) == 0;
    }

    private boolean coincideRangoPrecio(CatProductJsonDto p, Double precioMin, Double precioMax) {
        if (precioMin == null && precioMax == null) {
            return true;
        }
        boolean esAbierto = "2".equals(p.getTipoFront()) || p.getPrecio() == null || Double.compare(p.getPrecio(), 0.0) == 0;
        if (esAbierto) {
            return false;
        }
        double precio = p.getPrecio();
        if (precioMin != null && precio < precioMin) {
            return false;
        }
        if (precioMax != null && precio > precioMax) {
            return false;
        }
        return true;
    }

    private boolean coincideBusqueda(CatProductJsonDto p, String busqueda) {
        if (busqueda == null || busqueda.isBlank()) {
            return true;
        }
        String term = busqueda.trim().toLowerCase(Locale.ROOT);
        String nombreProd = p.getProducto() != null ? p.getProducto().toLowerCase(Locale.ROOT) : "";
        String nombreServ = p.getServicio() != null ? p.getServicio().toLowerCase(Locale.ROOT) : "";
        String categoria = p.getNombreCategoria() != null ? p.getNombreCategoria().toLowerCase(Locale.ROOT) : "";
        return nombreProd.contains(term) || nombreServ.contains(term) || categoria.contains(term);
    }

    @Override
    public Optional<CatProductJsonDto> getProductById(String idProducto) {
        if (idProducto == null || idProducto.isBlank()) {
            return Optional.empty();
        }
        return mongoRepository.findByIdProducto(idProducto.trim())
                .map(this::mapToDto);
    }

    @Override
    public Map<String, CatProductJsonDto> getProductsByIds(Collection<String> idProductos) {
        if (idProductos == null || idProductos.isEmpty()) {
            return Map.of();
        }
        List<String> normalized = idProductos.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            return Map.of();
        }
        return mongoRepository.findByIdProductoIn(normalized).stream()
                .map(this::mapToDto)
                .collect(Collectors.toMap(
                        CatProductJsonDto::getIdProducto,
                        Function.identity(),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    @Override
    public List<CatProductJsonDto> getProductsByServicio(String idServicio) {
        if (idServicio == null || idServicio.isBlank()) {
            return List.of();
        }
        return mongoRepository.findByIdServicio(idServicio.trim()).stream()
                .map(this::mapToDto)
                .toList();
    }

    @Override
    public List<CatProductJsonDto> fetchProductListFromApi() {
        CatProductXmlDto xmlDto = client.getProductListXml();
        if (xmlDto == null || xmlDto.getProducts() == null) {
            return List.of();
        }
        return xmlDto.getProducts().stream()
                .map(this::mapXmlElementToDto)
                .toList();
    }

    private CatProductJsonDto mapXmlElementToDto(CatProductXmlDto.ProductXmlItem p) {
        Double precioParsed = parsearPrecio(p.getPrecio());
        String tipoOperacion = resolverTipoOperacionSugerido(p.getIdCatTipoServicio(), p.getTipoFront());
        return CatProductJsonDto.builder()
                .idProducto(p.getIdProducto())
                .idServicio(p.getIdServicio())
                .servicio(p.getServicio())
                .producto(p.getNombreProducto())
                .precio(precioParsed)
                .idCatTipoServicio(p.getIdCatTipoServicio())
                .nombreCategoria(resolverNombreCategoria(p.getIdCatTipoServicio()))
                .tipoFront(p.getTipoFront())
                .tipoOperacionSugerido(tipoOperacion)
                .hasDigitoVerificador(p.getHasDigitoVerificador())
                .showAyuda(p.getShowAyuda())
                .tipoReferencia(p.getTipoReferencia())
                .legend(p.getLegend())
                .status(ProductStatusEnum.ACTIVE)
                .imagenUrl(construirImagenUrl(p.getIdServicio()))
                .imagenAyudaUrl(construirImagenAyudaUrl(p.getIdServicio(), p.getShowAyuda()))
                .etiquetaReferencia(resolverEtiquetaReferencia(p.getTipoReferencia(), tipoOperacion))
                .esMontoVariable(esMontoVariable(p.getTipoFront(), precioParsed))
                .build();
    }

    private Double parsearPrecio(String precioRaw) {
        if (precioRaw == null || precioRaw.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(precioRaw.trim());
        } catch (NumberFormatException ex) {
            log.debug("Precio no numérico recibido en catálogo: {}", precioRaw);
            return null;
        }
    }

    @Override
    public void syncProductsToMongo() {
        List<CatProductJsonDto> list = fetchProductListFromApi();
        if (list == null || list.isEmpty()) {
            log.warn("El catálogo devuelto por GestoPago está vacío o no pudo descargarse. Se conservan los datos previos en Mongo.");
            return;
        }

        mongoRepository.deleteAll();

        List<CatProductMongo> mongoList = list.stream().map(dto ->
                CatProductMongo.builder()
                        .idProducto(dto.getIdProducto())
                        .idServicio(dto.getIdServicio())
                        .servicio(dto.getServicio())
                        .producto(dto.getProducto())
                        .precio(dto.getPrecio())
                        .idCatTipoServicio(dto.getIdCatTipoServicio())
                        .tipoFront(dto.getTipoFront())
                        .hasDigitoVerificador(dto.getHasDigitoVerificador())
                        .showAyuda(dto.getShowAyuda())
                        .tipoReferencia(dto.getTipoReferencia())
                        .legend(dto.getLegend())
                        .status(dto.getStatus())
                        .build()
        ).toList();

        mongoRepository.saveAll(mongoList);
        log.info("Sincronización a MongoDB exitosa. Total de productos guardados con ficha completa: {}", mongoList.size());
    }

    private CatProductJsonDto mapToDto(CatProductMongo m) {
        String tipoOperacion = resolverTipoOperacionSugerido(m.getIdCatTipoServicio(), m.getTipoFront());
        return CatProductJsonDto.builder()
                .idProducto(m.getIdProducto())
                .idServicio(m.getIdServicio())
                .servicio(m.getServicio())
                .producto(m.getProducto())
                .precio(m.getPrecio())
                .idCatTipoServicio(m.getIdCatTipoServicio())
                .nombreCategoria(resolverNombreCategoria(m.getIdCatTipoServicio()))
                .tipoFront(m.getTipoFront())
                .tipoOperacionSugerido(tipoOperacion)
                .hasDigitoVerificador(m.getHasDigitoVerificador())
                .showAyuda(m.getShowAyuda())
                .tipoReferencia(m.getTipoReferencia())
                .legend(m.getLegend())
                .status(m.getStatus() != null ? m.getStatus() : ProductStatusEnum.ACTIVE)
                .imagenUrl(construirImagenUrl(m.getIdServicio()))
                .imagenAyudaUrl(construirImagenAyudaUrl(m.getIdServicio(), m.getShowAyuda()))
                .etiquetaReferencia(resolverEtiquetaReferencia(m.getTipoReferencia(), tipoOperacion))
                .esMontoVariable(esMontoVariable(m.getTipoFront(), m.getPrecio()))
                .build();
    }

    private boolean esAdministradorActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public static String construirImagenUrl(String idServicio) {
        if (idServicio == null || idServicio.isBlank()) {
            return null;
        }
        return String.format(URL_IMAGEN_SERVICIO, idServicio.trim());
    }

    public static String construirImagenAyudaUrl(String idServicio, Boolean showAyuda) {
        if (!Boolean.TRUE.equals(showAyuda) || idServicio == null || idServicio.isBlank()) {
            return null;
        }
        return String.format(URL_IMAGEN_AYUDA, idServicio.trim());
    }

    public static String resolverEtiquetaReferencia(String tipoReferencia, String tipoOperacionSugerido) {
        String ref = tipoReferencia != null ? tipoReferencia.trim().toLowerCase(Locale.ROOT) : "";
        return switch (ref) {
            case "a" -> "Número telefónico (10 dígitos)";
            case "b" -> "Número de servicio / cuenta o contrato";
            case "bc" -> "Código de barras o referencia de servicio";
            case "c" -> "Identificador, teléfono o número de cliente";
            default -> "RECARGA".equals(tipoOperacionSugerido)
                    ? "Número telefónico (10 dígitos)"
                    : "Referencia / Identificador del servicio";
        };
    }

    public static boolean esMontoVariable(String tipoFront, Double precio) {
        return "2".equals(tipoFront != null ? tipoFront.trim() : "")
                || precio == null
                || precio <= 0.0;
    }

    public static String resolverNombreCategoria(String idCatTipoServicio) {
        if (idCatTipoServicio == null) {
            return "Otros Servicios";
        }
        return switch (idCatTipoServicio.trim()) {
            case "1" -> "Recargas Movistar";
            case "2" -> "Recargas Telcel";
            case "3" -> "Recargas AT&T";
            case "4" -> "Recargas Unefon";
            case "5" -> "Pago de Servicios";
            case "6" -> "Nextel / Telefonía";
            case "7" -> "Impuestos y Gobierno";
            case "8" -> "Productos Financieros";
            case "9" -> "Venta por Catálogo";
            case "10" -> "Pines y Tarjetas Prepago";
            case "11" -> "Entretenimiento y Gift Cards";
            case "12" -> "Recargas Virgin Mobile";
            case "13" -> "Otras Recargas y Telefonía Virtual";
            case "14" -> "Seguros";
            case "15" -> "Agua Potable";
            case "16" -> "Juegos y Sorteos";
            case "17" -> "Recargas MazTiempo";
            case "18" -> "Autopistas y Transportes";
            case "19" -> "Internet Prepago";
            case "50" -> "Pagos Digitales y SPEI";
            case "60" -> "Envíos de Dinero / Cash-In";
            default -> "Otros Servicios";
        };
    }

    public static String resolverTipoOperacionSugerido(String idCatTipoServicio, String tipoFront) {
        String cat = idCatTipoServicio != null ? idCatTipoServicio.trim() : "";
        if (CATEGORIAS_GIFTCARD.contains(cat)) {
            return "GIFTCARD";
        }
        if ("2".equals(tipoFront) || (!cat.isEmpty() && !CATEGORIAS_RECARGA.contains(cat))) {
            return "PAGO_SERVICIO";
        }
        return "RECARGA";
    }
}
