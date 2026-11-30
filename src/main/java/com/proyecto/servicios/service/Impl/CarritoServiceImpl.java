package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.postgres.CarritoItem;
import com.proyecto.servicios.entity.postgres.Usuario;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.CarritoActualizarItemRequestDto;
import com.proyecto.servicios.model.CarritoAgregarRequestDto;
import com.proyecto.servicios.model.CarritoEliminarRequestDto;
import com.proyecto.servicios.model.CarritoItemResponseDto;
import com.proyecto.servicios.model.CarritoResponseDto;
import com.proyecto.servicios.model.CarritoSeleccionarTodosRequestDto;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.repositorys.postgres.CarritoItemRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.CarritoService;
import com.proyecto.servicios.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CarritoServiceImpl implements CarritoService {

    private static final int MAX_QUANTITY_PER_PRODUCT = 10;

    private final CarritoItemRepository carritoItemRepository;
    private final UsuarioRepository usuarioRepository;
    private final ProductService productService;

    @Override
    @Transactional
    public CarritoResponseDto obtenerMiCarrito() {
        Usuario usuario = obtenerUsuarioAutenticado();
        return construirCarritoResponse(usuario.getId());
    }

    @Override
    @Transactional
    public CarritoResponseDto agregarItem(CarritoAgregarRequestDto request) {
        Usuario usuario = obtenerUsuarioAutenticado();
        String idProducto = request.getIdProducto().trim();
        int cantidadSolicitada = request.getCantidad() != null ? request.getCantidad() : 1;

        CatProductJsonDto product = productService.getProductById(idProducto)
                .orElseThrow(() -> new ResourceNotFoundException("El producto indicado no existe en el catálogo."));
        if (product.getStatus() != null && product.getStatus() != ProductStatusEnum.ACTIVE) {
            throw new BusinessRuleException("El producto seleccionado no está disponible actualmente.");
        }

        int maxQty = maxCantidadParaProducto(product);
        CarritoItem item = carritoItemRepository.findByUsuarioIdAndIdProducto(usuario.getId(), idProducto)
                .orElse(null);

        if (item != null) {
            int nuevaCantidad = Math.min(maxQty, item.getCantidad() + cantidadSolicitada);
            item.setCantidad(nuevaCantidad);
            item.setSeleccionado(true);
            carritoItemRepository.save(item);
        } else {
            int cantidadInicial = Math.min(maxQty, Math.max(1, cantidadSolicitada));
            CarritoItem nuevo = CarritoItem.builder()
                    .usuario(usuario)
                    .idProducto(idProducto)
                    .cantidad(cantidadInicial)
                    .seleccionado(true)
                    .build();
            carritoItemRepository.save(nuevo);
        }

        return construirCarritoResponse(usuario.getId());
    }

    @Override
    @Transactional
    public CarritoResponseDto actualizarItem(CarritoActualizarItemRequestDto request) {
        Usuario usuario = obtenerUsuarioAutenticado();
        String idProducto = request.getIdProducto().trim();

        CarritoItem item = carritoItemRepository.findByUsuarioIdAndIdProducto(usuario.getId(), idProducto)
                .orElseThrow(() -> new ResourceNotFoundException("El producto no se encuentra en tu carrito."));

        if (request.getCantidad() != null && request.getCantidad() <= 0) {
            carritoItemRepository.deleteByUsuarioIdAndIdProductoIn(usuario.getId(), List.of(idProducto));
            return construirCarritoResponse(usuario.getId());
        }

        if (request.getCantidad() != null) {
            int maxQty = productService.getProductById(idProducto)
                    .map(this::maxCantidadParaProducto)
                    .orElse(1);
            int clamped = Math.min(maxQty, Math.max(1, request.getCantidad()));
            item.setCantidad(clamped);
        }
        if (request.getSeleccionado() != null) {
            item.setSeleccionado(request.getSeleccionado());
        }
        if (request.getMontoVariable() != null) {
            item.setMontoVariable(normalizarMontoVariable(request.getMontoVariable()));
        }

        carritoItemRepository.save(item);
        return construirCarritoResponse(usuario.getId());
    }

    @Override
    @Transactional
    public CarritoResponseDto seleccionarTodos(CarritoSeleccionarTodosRequestDto request) {
        Usuario usuario = obtenerUsuarioAutenticado();
        List<CarritoItem> filas = carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(usuario.getId());
        if (!filas.isEmpty()) {
            boolean seleccionado = Boolean.TRUE.equals(request.getSeleccionado());
            for (CarritoItem fila : filas) {
                fila.setSeleccionado(seleccionado);
            }
            carritoItemRepository.saveAll(filas);
        }
        return construirCarritoResponse(usuario.getId());
    }

    @Override
    @Transactional
    public CarritoResponseDto eliminarItems(CarritoEliminarRequestDto request) {
        Usuario usuario = obtenerUsuarioAutenticado();
        Set<String> ids = new LinkedHashSet<>();
        if (request != null) {
            if (request.getIdProducto() != null && !request.getIdProducto().isBlank()) {
                ids.add(request.getIdProducto().trim());
            }
            if (request.getIdProductos() != null) {
                for (String id : request.getIdProductos()) {
                    if (id != null && !id.isBlank()) {
                        ids.add(id.trim());
                    }
                }
            }
        }

        if (ids.isEmpty()) {
            throw new BusinessRuleException("Debes indicar al menos un idProducto a eliminar.");
        }

        carritoItemRepository.deleteByUsuarioIdAndIdProductoIn(usuario.getId(), ids);
        return construirCarritoResponse(usuario.getId());
    }

    @Override
    @Transactional
    public CarritoResponseDto vaciarCarrito() {
        Usuario usuario = obtenerUsuarioAutenticado();
        carritoItemRepository.deleteByUsuarioId(usuario.getId());
        return CarritoResponseDto.builder()
                .items(List.of())
                .totalItemsCount(0)
                .totalUnitsCount(0)
                .selectedUnitsCount(0)
                .selectedTotal(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    private CarritoResponseDto construirCarritoResponse(Long usuarioId) {
        List<CarritoItem> filas = carritoItemRepository.findByUsuarioIdOrderByFechaCreacionAscIdAsc(usuarioId);
        if (filas.isEmpty()) {
            return CarritoResponseDto.builder()
                    .items(List.of())
                    .totalItemsCount(0)
                    .totalUnitsCount(0)
                    .selectedUnitsCount(0)
                    .selectedTotal(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .build();
        }

        List<String> productIds = filas.stream()
                .map(CarritoItem::getIdProducto)
                .toList();
        Map<String, CatProductJsonDto> catalogMap = productService.getProductsByIds(productIds);

        List<String> obsoletos = new ArrayList<>();
        List<CarritoItemResponseDto> itemsDto = new ArrayList<>();
        int totalUnits = 0;
        int selectedUnits = 0;
        BigDecimal selectedTotal = BigDecimal.ZERO;

        for (CarritoItem fila : filas) {
            CatProductJsonDto product = catalogMap.get(fila.getIdProducto());
            if (product == null || (product.getStatus() != null && product.getStatus() != ProductStatusEnum.ACTIVE)) {
                obsoletos.add(fila.getIdProducto());
                continue;
            }

            int maxQty = maxCantidadParaProducto(product);
            int rawQty = fila.getCantidad() != null ? fila.getCantidad() : 1;
            int qty = Math.min(maxQty, Math.max(1, rawQty));
            if (rawQty != qty) {
                fila.setCantidad(qty);
                carritoItemRepository.save(fila);
            }
            boolean selected = Boolean.TRUE.equals(fila.getSeleccionado());
            String montoVar = fila.getMontoVariable() != null ? fila.getMontoVariable() : "";

            itemsDto.add(CarritoItemResponseDto.builder()
                    .product(product)
                    .quantity(qty)
                    .selected(selected)
                    .montoVariable(montoVar)
                    .build());

            totalUnits += qty;
            if (selected) {
                selectedUnits += qty;
                BigDecimal unitPrice = resolverPrecioUnitario(product, montoVar);
                selectedTotal = selectedTotal.add(unitPrice.multiply(BigDecimal.valueOf(qty)));
            }
        }

        if (!obsoletos.isEmpty()) {
            carritoItemRepository.deleteByUsuarioIdAndIdProductoIn(usuarioId, obsoletos);
            log.info("Se limpiaron {} productos no disponibles del carrito del usuario {}", obsoletos.size(), usuarioId);
        }

        return CarritoResponseDto.builder()
                .items(itemsDto)
                .totalItemsCount(itemsDto.size())
                .totalUnitsCount(totalUnits)
                .selectedUnitsCount(selectedUnits)
                .selectedTotal(selectedTotal.setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    private BigDecimal resolverPrecioUnitario(CatProductJsonDto product, String montoVariable) {
        boolean esAbierto = Boolean.TRUE.equals(product.getEsMontoVariable())
                || "2".equals(product.getTipoFront())
                || product.getPrecio() == null
                || product.getPrecio() <= 0.0;
        if (esAbierto) {
            if (montoVariable == null || montoVariable.isBlank()) {
                return BigDecimal.ZERO;
            }
            try {
                BigDecimal parsed = new BigDecimal(montoVariable.trim());
                return parsed.compareTo(BigDecimal.ZERO) > 0 ? parsed : BigDecimal.ZERO;
            } catch (NumberFormatException ex) {
                return BigDecimal.ZERO;
            }
        }
        return BigDecimal.valueOf(product.getPrecio());
    }

    private String normalizarMontoVariable(String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            BigDecimal parsed = new BigDecimal(trimmed);
            if (parsed.compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessRuleException("El monto variable no puede ser negativo.");
            }
            return trimmed;
        } catch (NumberFormatException ex) {
            throw new BusinessRuleException("El monto variable debe ser un valor numérico válido.");
        }
    }

    private boolean permiteCantidadMultiple(CatProductJsonDto product) {
        if (product == null) {
            return false;
        }
        String tipoOp = product.getTipoOperacionSugerido();
        String idCat = product.getIdCatTipoServicio();
        return "GIFTCARD".equalsIgnoreCase(tipoOp)
                || "COMPRA_PIN".equalsIgnoreCase(tipoOp)
                || "10".equals(idCat)
                || "11".equals(idCat);
    }

    private int maxCantidadParaProducto(CatProductJsonDto product) {
        return permiteCantidadMultiple(product) ? MAX_QUANTITY_PER_PRODUCT : 1;
    }

    private Usuario obtenerUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null
                || "anonymousUser".equals(auth.getPrincipal())) {
            throw new UnauthorizedOperationException("Sesión no autenticada para acceder al carrito.");
        }
        String correo = auth.getName();
        if (correo == null || correo.isBlank()) {
            throw new UnauthorizedOperationException("Sesión inválida para acceder al carrito.");
        }
        String correoNorm = correo.trim();
        Usuario usuario = usuarioRepository.findByCorreo(correoNorm)
                .or(() -> usuarioRepository.findByCorreoIgnoreCase(correoNorm))
                .orElseThrow(() -> new UnauthorizedOperationException("Usuario autenticado no encontrado."));
        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UnauthorizedOperationException("El usuario autenticado se encuentra inactivo.");
        }
        return usuario;
    }
}
