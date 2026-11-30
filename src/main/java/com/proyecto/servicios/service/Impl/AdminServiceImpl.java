package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.DuplicatedResourceException;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.model.*;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductQueryRequest;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.gestopago.ProductoAdminRequestDto;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.AdminService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final CuentaRepository cuentaRepository;
    private final TransaccionPagoRepository transaccionPagoRepository;
    private final CatProductMongoRepository catProductMongoRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(readOnly = true)
    public AdminResumenResponseDto obtenerResumen() {
        long totalClientes = clienteRepository.count();
        long clientesActivos = clienteRepository.countByActivoTrue();
        long totalUsuarios = usuarioRepository.count();
        long totalAdmins = usuarioRepository.countByRol(RolEnum.ADMIN);
        long totalCuentas = cuentaRepository.count();
        BigDecimal saldoGlobal = cuentaRepository.sumarSaldoGlobal();
        long totalTransacciones = transaccionPagoRepository.count();
        long exitosas = transaccionPagoRepository.countByEstado(EstadoTransaccion.EXITOSA);
        long rechazadas = transaccionPagoRepository.countByEstado(EstadoTransaccion.RECHAZADA);
        long pendientes = transaccionPagoRepository.countByEstado(EstadoTransaccion.PENDIENTE_CONCILIACION);

        long totalProductos = 0L;
        boolean catalogoDisponible = false;
        try {
            totalProductos = catProductMongoRepository.count();
            catalogoDisponible = true;
        } catch (Exception e) {
            log.warn("No fue posible consultar conteo de productos en MongoDB: {}", e.getMessage());
        }

        return AdminResumenResponseDto.builder()
                .totalClientes(totalClientes)
                .clientesActivos(clientesActivos)
                .totalUsuarios(totalUsuarios)
                .totalAdmins(totalAdmins)
                .totalCuentas(totalCuentas)
                .saldoGlobalCuentas(saldoGlobal != null ? saldoGlobal : BigDecimal.ZERO)
                .totalTransacciones(totalTransacciones)
                .transaccionesExitosas(exitosas)
                .transaccionesRechazadas(rechazadas)
                .transaccionesPendientes(pendientes)
                .totalProductos(totalProductos)
                .catalogoDisponible(catalogoDisponible)
                .build();
    }

    @Override
    public CatProductJsonDto crearProducto(ProductoAdminRequestDto dto) {
        String idProducto = dto.getIdProducto().trim();
        if (catProductMongoRepository.findByIdProducto(idProducto).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un producto en catálogo con idProducto: " + idProducto);
        }
        CatProductMongo nuevo = CatProductMongo.builder()
                .idProducto(idProducto)
                .idServicio(dto.getIdServicio().trim())
                .servicio(dto.getServicio().trim())
                .producto(dto.getProducto().trim())
                .precio(dto.getPrecio() != null ? dto.getPrecio() : 0.0)
                .idCatTipoServicio(dto.getIdCatTipoServicio().trim())
                .tipoFront(dto.getTipoFront() != null && !dto.getTipoFront().isBlank() ? dto.getTipoFront().trim() : "1")
                .hasDigitoVerificador(Boolean.TRUE.equals(dto.getHasDigitoVerificador()))
                .showAyuda(Boolean.TRUE.equals(dto.getShowAyuda()))
                .tipoReferencia(limpiarTextoOpcional(dto.getTipoReferencia()))
                .legend(limpiarTextoOpcional(dto.getLegend()))
                .status(dto.getStatus() != null ? dto.getStatus() : ProductStatusEnum.ACTIVE)
                .build();
        return mapearProducto(catProductMongoRepository.save(nuevo));
    }

    @Override
    public CatProductJsonDto actualizarProducto(ProductoAdminRequestDto dto) {
        String idProducto = dto.getIdProducto().trim();
        CatProductMongo existente = catProductMongoRepository.findByIdProducto(idProducto)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el producto con idProducto: " + idProducto));

        existente.setIdServicio(dto.getIdServicio().trim());
        existente.setServicio(dto.getServicio().trim());
        existente.setProducto(dto.getProducto().trim());
        existente.setPrecio(dto.getPrecio() != null ? dto.getPrecio() : existente.getPrecio());
        existente.setIdCatTipoServicio(dto.getIdCatTipoServicio().trim());
        if (dto.getTipoFront() != null && !dto.getTipoFront().isBlank()) {
            existente.setTipoFront(dto.getTipoFront().trim());
        }
        if (dto.getHasDigitoVerificador() != null) {
            existente.setHasDigitoVerificador(dto.getHasDigitoVerificador());
        }
        if (dto.getShowAyuda() != null) {
            existente.setShowAyuda(dto.getShowAyuda());
        }
        if (dto.getTipoReferencia() != null) {
            existente.setTipoReferencia(limpiarTextoOpcional(dto.getTipoReferencia()));
        }
        if (dto.getLegend() != null) {
            existente.setLegend(limpiarTextoOpcional(dto.getLegend()));
        }
        if (dto.getStatus() != null) {
            existente.setStatus(dto.getStatus());
        }

        return mapearProducto(catProductMongoRepository.save(existente));
    }

    @Override
    public void eliminarProducto(ProductQueryRequest request) {
        if (request == null || request.getIdProducto() == null || request.getIdProducto().isBlank()) {
            throw new BusinessRuleException("El idProducto es obligatorio para eliminar el producto.");
        }
        String idProducto = request.getIdProducto().trim();
        CatProductMongo existente = catProductMongoRepository.findByIdProducto(idProducto)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el producto con idProducto: " + idProducto));
        catProductMongoRepository.delete(existente);
    }

    @Override
    @Transactional
    public UsuarioResponseDto crearUsuarioAdmin(AdminCreacionUsuarioDto dto) {
        String correo = dto.getCorreo().trim().toLowerCase(java.util.Locale.ROOT);
        if (usuarioRepository.findByCorreoIgnoreCase(correo).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un usuario registrado con el correo: " + correo);
        }

        Cliente cliente = null;
        if (dto.getClienteId() != null) {
            cliente = clienteRepository.findById(dto.getClienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró un cliente con ID: " + dto.getClienteId()));
            if (cliente.getUsuario() != null) {
                throw new BusinessRuleException("El cliente especificado ya tiene un usuario asociado.");
            }
        }

        RolEnum rolAsignado = dto.getRol() != null ? dto.getRol() : RolEnum.ADMIN;
        Usuario usuario = Usuario.builder()
                .correo(correo)
                .password(passwordEncoder.encode(dto.getPassword()))
                .activo(true)
                .rol(rolAsignado)
                .cliente(cliente)
                .build();

        Usuario guardado = usuarioRepository.save(usuario);
        if (cliente != null) {
            cliente.setUsuario(guardado);
            clienteRepository.save(cliente);
        }

        return mapearUsuario(guardado);
    }

    @Override
    @Transactional
    public UsuarioResponseDto actualizarUsuario(AdminActualizacionUsuarioDto dto) {
        Usuario usuario = usuarioRepository.findById(dto.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró un usuario con ID: " + dto.getId()));

        validarProteccionAdministrador(usuario, dto);

        if (dto.getRol() != null) {
            usuario.setRol(dto.getRol());
        }
        if (dto.getActivo() != null) {
            usuario.setActivo(dto.getActivo());
            if (Boolean.FALSE.equals(dto.getActivo())) {
                limpiarSesion(usuario);
            }
        }
        if (Boolean.TRUE.equals(dto.getDesbloquear())) {
            usuario.setIntentosFallidosAuth(0);
            usuario.setBloqueadoHasta(null);
        }
        if (Boolean.TRUE.equals(dto.getForzarCierreSesion())) {
            limpiarSesion(usuario);
        }
        if (dto.getNuevaPassword() != null && !dto.getNuevaPassword().isBlank()) {
            usuario.setPassword(passwordEncoder.encode(dto.getNuevaPassword()));
            limpiarSesion(usuario);
        }

        return mapearUsuario(usuarioRepository.save(usuario));
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ComprobantePagoResponseDto> buscarTransacciones(AdminTransaccionBusquedaRequestDto dto) {
        AdminTransaccionBusquedaRequestDto filtro = dto != null ? dto : new AdminTransaccionBusquedaRequestDto();

        Specification<TransaccionPago> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<TransaccionPago, Cuenta> cuentaJoin = root.join("cuenta", JoinType.LEFT);
            Join<Cuenta, Cliente> clienteJoin = cuentaJoin.join("cliente", JoinType.LEFT);

            if (filtro.getCorreo() != null && !filtro.getCorreo().isBlank()) {
                predicates.add(cb.like(cb.lower(clienteJoin.get("correoElectronico")),
                        "%" + filtro.getCorreo().trim().toLowerCase() + "%"));
            }
            if (filtro.getNumeroCuenta() != null && !filtro.getNumeroCuenta().isBlank()) {
                predicates.add(cb.equal(cuentaJoin.get("numeroCuenta"), filtro.getNumeroCuenta().trim()));
            }
            if (filtro.getUpc() != null && !filtro.getUpc().isBlank()) {
                predicates.add(cb.like(cb.upper(root.get("upc")),
                        "%" + filtro.getUpc().trim().toUpperCase() + "%"));
            }
            if (filtro.getIdProducto() != null && !filtro.getIdProducto().isBlank()) {
                predicates.add(cb.equal(root.get("idProducto"), filtro.getIdProducto().trim()));
            }
            if (filtro.getEstado() != null && !filtro.getEstado().isBlank() && !"TODOS".equalsIgnoreCase(filtro.getEstado().trim())) {
                try {
                    EstadoTransaccion estado = EstadoTransaccion.valueOf(filtro.getEstado().trim().toUpperCase());
                    predicates.add(cb.equal(root.get("estado"), estado));
                } catch (IllegalArgumentException ex) {
                    throw new BusinessRuleException("Estado de transacción no válido: " + filtro.getEstado());
                }
            }
            if (filtro.getFechaInicio() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaTransaccion"), filtro.getFechaInicio().atStartOfDay()));
            }
            if (filtro.getFechaFin() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaTransaccion"), filtro.getFechaFin().atTime(23, 59, 59)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        int page = (filtro.getPage() != null && filtro.getPage() >= 0) ? filtro.getPage() : 0;
        int size = (filtro.getSize() != null && filtro.getSize() > 0) ? filtro.getSize() : 15;
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "fechaTransaccion"));

        Page<TransaccionPago> pagina = transaccionPagoRepository.findAll(spec, pageable);
        List<ComprobantePagoResponseDto> contenido = pagina.getContent().stream()
                .map(this::mapearTransaccion)
                .toList();

        return PaginatedResponse.<ComprobantePagoResponseDto>builder()
                .contenido(contenido)
                .paginaActual(pagina.getNumber())
                .tamanoPagina(pagina.getSize())
                .totalElementos(pagina.getTotalElements())
                .totalPaginas(pagina.getTotalPages())
                .esPrimera(pagina.isFirst())
                .esUltima(pagina.isLast())
                .build();
    }

    private void validarProteccionAdministrador(Usuario usuario, AdminActualizacionUsuarioDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.getName() != null) ? auth.getName().trim() : null;
        if (correoAutenticado != null && correoAutenticado.equalsIgnoreCase(usuario.getCorreo())) {
            if (Boolean.FALSE.equals(dto.getActivo())) {
                throw new BusinessRuleException("No puedes desactivar tu propia cuenta de administrador mientras tienes la sesión activa.");
            }
            if (dto.getRol() != null && dto.getRol() != RolEnum.ADMIN) {
                throw new BusinessRuleException("No puedes degradar tu propio rol de administrador.");
            }
        }

        boolean esAdminActivoActual = usuario.getRol() == RolEnum.ADMIN && Boolean.TRUE.equals(usuario.getActivo());
        boolean intentaDesactivar = Boolean.FALSE.equals(dto.getActivo());
        boolean intentaDegradar = dto.getRol() != null && dto.getRol() != RolEnum.ADMIN;
        if (esAdminActivoActual && (intentaDesactivar || intentaDegradar)) {
            long adminsActivos = usuarioRepository.countByRolAndActivoTrue(RolEnum.ADMIN);
            if (adminsActivos <= 1) {
                throw new BusinessRuleException("Debe permanecer al menos un administrador activo en la plataforma.");
            }
        }
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void limpiarSesion(Usuario usuario) {
        usuario.setSessionIdActivo(null);
        usuario.setPlataformaActiva(null);
        usuario.setFechaExpiracionSesion(null);
    }

    private UsuarioResponseDto mapearUsuario(Usuario u) {
        LocalDateTime ahora = LocalDateTime.now(ZONA_MX);
        boolean bloqueado = u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora);
        return UsuarioResponseDto.builder()
                .id(u.getId())
                .clienteId(u.getCliente() != null ? u.getCliente().getId() : null)
                .correo(u.getCorreo())
                .rol(u.getRol() != null ? u.getRol().name() : RolEnum.CLIENTE.name())
                .activo(u.getActivo())
                .bloqueado(bloqueado)
                .bloqueadoHasta(u.getBloqueadoHasta())
                .fechaCreacion(u.getFechaCreacion())
                .fechaActualizacion(u.getFechaActualizacion())
                .build();
    }

    private CatProductJsonDto mapearProducto(CatProductMongo m) {
        String tipoOperacion = ProductServiceImpl.resolverTipoOperacionSugerido(m.getIdCatTipoServicio(), m.getTipoFront());
        return CatProductJsonDto.builder()
                .idProducto(m.getIdProducto())
                .idServicio(m.getIdServicio())
                .servicio(m.getServicio())
                .producto(m.getProducto())
                .precio(m.getPrecio())
                .idCatTipoServicio(m.getIdCatTipoServicio())
                .nombreCategoria(ProductServiceImpl.resolverNombreCategoria(m.getIdCatTipoServicio()))
                .tipoFront(m.getTipoFront())
                .tipoOperacionSugerido(tipoOperacion)
                .hasDigitoVerificador(m.getHasDigitoVerificador())
                .showAyuda(m.getShowAyuda())
                .tipoReferencia(m.getTipoReferencia())
                .legend(m.getLegend())
                .status(m.getStatus() != null ? m.getStatus() : ProductStatusEnum.ACTIVE)
                .imagenUrl(ProductServiceImpl.construirImagenUrl(m.getIdServicio()))
                .imagenAyudaUrl(ProductServiceImpl.construirImagenAyudaUrl(m.getIdServicio(), m.getShowAyuda()))
                .etiquetaReferencia(ProductServiceImpl.resolverEtiquetaReferencia(m.getTipoReferencia(), tipoOperacion))
                .esMontoVariable(ProductServiceImpl.esMontoVariable(m.getTipoFront(), m.getPrecio()))
                .build();
    }

    private ComprobantePagoResponseDto mapearTransaccion(TransaccionPago tx) {
        Cuenta cuenta = tx.getCuenta();
        Cliente cliente = cuenta != null ? cuenta.getCliente() : null;
        String nombreTitular = cliente != null
                ? (cliente.getNombre() + (cliente.getApellidoPaterno() != null ? " " + cliente.getApellidoPaterno() : ""))
                : null;
        return ComprobantePagoResponseDto.builder()
                .transaccionId(tx.getId())
                .numeroCuenta(cuenta != null ? cuenta.getNumeroCuenta() : null)
                .idProducto(tx.getIdProducto())
                .nombreProducto(tx.getNombreProducto())
                .idServicio(tx.getIdServicio())
                .nombreServicio(tx.getNombreServicio())
                .idTxProveedor(tx.getIdTxProveedor())
                .numAutorizacion(tx.getNumAutorizacion())
                .upc(tx.getUpc())
                .idOperacionCliente(tx.getIdOperacionCliente())
                .bandera(tx.getBandera())
                .telefono(tx.getTelefono())
                .referencia(tx.getReferencia())
                .pinGiftCard(tx.getPinGiftCard())
                .monto(tx.getMonto())
                .nuevoSaldoCuenta(cuenta != null ? cuenta.getSaldo() : null)
                .codigoRespuesta(tx.getCodigoRespuesta())
                .mensajeRespuesta(tx.getMensajeRespuesta())
                .estadoTransaccion(tx.getEstado() != null ? tx.getEstado().name() : null)
                .fechaTransaccion(tx.getFechaTransaccion())
                .correoTitular(cliente != null ? cliente.getCorreoElectronico() : null)
                .nombreTitular(nombreTitular)
                .build();
    }
}
