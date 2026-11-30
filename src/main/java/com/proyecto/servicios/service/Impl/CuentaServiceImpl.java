package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.postgres.Cliente;
import com.proyecto.servicios.entity.postgres.Cuenta;
import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import com.proyecto.servicios.entity.postgres.EstatusCuenta;
import com.proyecto.servicios.entity.postgres.Usuario;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.*;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.DepositoCuentaRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.CuentaService;
import com.proyecto.servicios.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
public class CuentaServiceImpl implements CuentaService {

    private static final int MAX_CUENTAS_ACTIVAS_CLIENTE = 5;
    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");

    private final CuentaRepository cuentaRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private DepositoCuentaRepository depositoCuentaRepository;
    private EmailService emailService;

    public CuentaServiceImpl(CuentaRepository cuentaRepository, ClienteRepository clienteRepository,
                             UsuarioRepository usuarioRepository) {
        this.cuentaRepository = cuentaRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Autowired(required = false)
    public void setDepositoCuentaRepository(DepositoCuentaRepository depositoCuentaRepository) {
        this.depositoCuentaRepository = depositoCuentaRepository;
    }

    @Autowired(required = false)
    public void setEmailService(EmailService emailService) {
        this.emailService = emailService;
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<CuentaResponseDto> buscar(CuentaBusquedaRequestDto dto) {
        Specification<Cuenta> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();

            if (dto.getNumeroCuenta() != null && !dto.getNumeroCuenta().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("numeroCuenta")),
                        "%" + dto.getNumeroCuenta().trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (dto.getClienteId() != null) {
                predicates.add(cb.equal(root.get("cliente").get("id"), dto.getClienteId()));
            }
            if (dto.getEstatus() != null) {
                predicates.add(cb.equal(root.get("estatus"), dto.getEstatus()));
            }
            if (dto.getTitular() != null && !dto.getTitular().isBlank()) {
                var clienteJoin = root.join("cliente", jakarta.persistence.criteria.JoinType.LEFT);
                String pat = "%" + dto.getTitular().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(clienteJoin.get("nombre"), "")), pat),
                        cb.like(cb.lower(cb.coalesce(clienteJoin.get("apellidoPaterno"), "")), pat),
                        cb.like(cb.lower(cb.coalesce(clienteJoin.get("correoElectronico"), "")), pat)
                ));
            }
            if (dto.getSaldoMin() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("saldo"), dto.getSaldoMin()));
            }
            if (dto.getSaldoMax() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("saldo"), dto.getSaldoMax()));
            }

            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        int page = (dto.getPage() != null && dto.getPage() >= 0) ? dto.getPage() : 0;
        int size = (dto.getSize() != null && dto.getSize() > 0) ? dto.getSize() : 10;
        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        if (dto.getOrdenarPor() != null) {
            sort = switch (dto.getOrdenarPor().trim().toUpperCase(Locale.ROOT)) {
                case "SALDO_DESC" -> Sort.by(Sort.Direction.DESC, "saldo");
                case "SALDO_ASC" -> Sort.by(Sort.Direction.ASC, "saldo");
                default -> Sort.by(Sort.Direction.DESC, "id");
            };
        }
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<Cuenta> pagina = cuentaRepository.findAll(spec, pageable);

        if (pagina.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron cuentas con los criterios de búsqueda proporcionados.");
        }

        List<CuentaResponseDto> contenido = pagina.getContent().stream()
                .map(this::mapearAResponse)
                .toList();

        return PaginatedResponse.<CuentaResponseDto>builder()
                .contenido(contenido)
                .paginaActual(pagina.getNumber())
                .tamanoPagina(pagina.getSize())
                .totalElementos(pagina.getTotalElements())
                .totalPaginas(pagina.getTotalPages())
                .esPrimera(pagina.isFirst())
                .esUltima(pagina.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CuentaResponseDto> obtenerMisCuentas() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new BusinessRuleException("No se encontró una sesión autenticada válida.");
        }
        String correo = auth.getName();
        Optional<Long> clienteIdOpt = usuarioRepository.findByCorreo(correo)
                .map(Usuario::getCliente)
                .map(Cliente::getId)
                .or(() -> clienteRepository.findByCorreoElectronico(correo).map(Cliente::getId));

        return clienteIdOpt
                .map(id -> cuentaRepository.findByClienteId(id).stream()
                        .map(this::mapearAResponse)
                        .toList())
                .orElse(List.of());
    }

    @Override
    @Transactional
    public CuentaResponseDto crearCuenta(CuentaCreacionRequestDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean esAdmin = esAdministrador(auth);
        Long clienteIdObjetivo = resolverClienteIdObjetivo(dto, auth, esAdmin);

        Cliente cliente = clienteRepository.findById(clienteIdObjetivo)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró un cliente con ID: " + clienteIdObjetivo));

        if (!esAdmin) {
            validarPropiedadCliente(cliente, auth);
            long activas = cuentaRepository.findByClienteId(cliente.getId()).stream()
                    .filter(c -> c.getEstatus() == EstatusCuenta.ACTIVA)
                    .count();
            if (activas >= MAX_CUENTAS_ACTIVAS_CLIENTE) {
                throw new BusinessRuleException("Has alcanzado el límite máximo de " + MAX_CUENTAS_ACTIVAS_CLIENTE + " cuentas activas.");
            }
        }

        if (Boolean.FALSE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("No se pueden crear cuentas para clientes inactivos.");
        }

        String numeroCuentaUnico = generarNumeroCuentaAleatorio();
        while (cuentaRepository.findByNumeroCuenta(numeroCuentaUnico).isPresent()) {
            numeroCuentaUnico = generarNumeroCuentaAleatorio();
        }

        Cuenta cuenta = Cuenta.builder()
                .numeroCuenta(numeroCuentaUnico)
                .saldo(BigDecimal.ZERO)
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();

        return mapearAResponse(cuentaRepository.save(cuenta));
    }

    @Override
    @Transactional
    public CuentaResponseDto depositar(DepositoCuentaRequestDto dto) {
        String numeroCuenta = dto.getNumeroCuenta().trim();
        Cuenta cuenta = cuentaRepository.findByNumeroCuentaForUpdate(numeroCuenta)
                .or(() -> cuentaRepository.findByNumeroCuenta(numeroCuenta))
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró una cuenta con número: " + numeroCuenta));

        if (cuenta.getEstatus() != EstatusCuenta.ACTIVA) {
            throw new BusinessRuleException("Solo se puede ingresar saldo a cuentas activas. Estatus actual: " + cuenta.getEstatus());
        }

        Cliente cliente = cuenta.getCliente();
        if (cliente != null && Boolean.FALSE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("El cliente titular de la cuenta se encuentra inactivo.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = esAdministrador(auth);
        if (!admin) {
            validarPropiedadCliente(cliente, auth);
        }

        BigDecimal saldoAnterior = cuenta.getSaldo() != null ? cuenta.getSaldo() : BigDecimal.ZERO;
        BigDecimal saldoNuevo = saldoAnterior.add(dto.getMonto());
        cuenta.setSaldo(saldoNuevo);
        Cuenta guardada = cuentaRepository.save(cuenta);

        LocalDateTime ahora = LocalDateTime.now(ZONA_MX);
        String folio = "DEP-" + ahora.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + "-" + String.format("%04d", secureRandom.nextInt(10000));
        String conceptoNorm = (dto.getConcepto() != null && !dto.getConcepto().isBlank())
                ? dto.getConcepto().trim()
                : "Depósito de saldo";
        String actor = (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal()))
                ? auth.getName()
                : (cliente != null ? cliente.getCorreoElectronico() : null);

        DepositoCuenta registro = DepositoCuenta.builder()
                .folio(folio)
                .cuenta(guardada)
                .numeroCuenta(guardada.getNumeroCuenta())
                .monto(dto.getMonto())
                .saldoAnterior(saldoAnterior)
                .saldoNuevo(saldoNuevo)
                .concepto(conceptoNorm.length() > 150 ? conceptoNorm.substring(0, 150) : conceptoNorm)
                .realizadoPor(actor)
                .origen(admin ? "DEPOSITO_ADMIN" : "DEPOSITO_DIRECTO")
                .fechaDeposito(ahora)
                .build();

        if (depositoCuentaRepository != null) {
            DepositoCuenta guardado = depositoCuentaRepository.save(registro);
            if (guardado != null) {
                registro = guardado;
            }
        }

        if (emailService != null && cliente != null && cliente.getCorreoElectronico() != null && !cliente.getCorreoElectronico().isBlank()) {
            try {
                String nombreTitular = ((cliente.getNombre() != null ? cliente.getNombre() : "") + " "
                        + (cliente.getApellidoPaterno() != null ? cliente.getApellidoPaterno() : "")).trim();
                String nombreFinal = nombreTitular.isBlank() ? "Cliente" : nombreTitular;
                emailService.enviarComprobanteDeposito(cliente.getCorreoElectronico(), nombreFinal, registro);
            } catch (Exception e) {
                log.warn("No se pudo enviar el comprobante de depósito por correo a {}: {}",
                        cliente.getCorreoElectronico(), e.getMessage());
            }
        }

        return mapearAResponse(guardada);
    }

    @Override
    @Transactional(readOnly = true)
    public HistorialDepositosResponseDto obtenerHistorialDepositos(HistorialDepositosRequestDto dto) {
        if (depositoCuentaRepository == null) {
            return HistorialDepositosResponseDto.builder()
                    .pagina(PaginatedResponse.<DepositoCuentaResponseDto>builder()
                            .contenido(List.of())
                            .paginaActual(0)
                            .tamanoPagina(10)
                            .totalElementos(0)
                            .totalPaginas(0)
                            .esPrimera(true)
                            .esUltima(true)
                            .build())
                    .totalDepositado(BigDecimal.ZERO)
                    .totalOperaciones(0)
                    .promedioDeposito(BigDecimal.ZERO)
                    .build();
        }

        HistorialDepositosRequestDto filtro = dto != null ? dto : new HistorialDepositosRequestDto();
        if (filtro.getMontoMin() != null && filtro.getMontoMax() != null
                && filtro.getMontoMin().compareTo(filtro.getMontoMax()) > 0) {
            throw new BusinessRuleException("El monto mínimo no puede ser mayor que el monto máximo.");
        }
        if (filtro.getFechaInicio() != null && filtro.getFechaFin() != null
                && filtro.getFechaInicio().isAfter(filtro.getFechaFin())) {
            throw new BusinessRuleException("La fecha de inicio no puede ser posterior a la fecha de fin.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = esAdministrador(auth);
        String numeroCuentaFiltro = (filtro.getNumeroCuenta() != null && !filtro.getNumeroCuenta().isBlank())
                ? filtro.getNumeroCuenta().trim()
                : null;

        List<String> cuentasPermitidas = null;
        if (!admin && auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            String correo = auth.getName();
            Optional<Long> clienteIdOpt = usuarioRepository.findByCorreo(correo)
                    .map(Usuario::getCliente)
                    .map(Cliente::getId)
                    .or(() -> clienteRepository.findByCorreoElectronico(correo).map(Cliente::getId));

            cuentasPermitidas = clienteIdOpt
                    .map(id -> cuentaRepository.findByClienteId(id).stream()
                            .map(Cuenta::getNumeroCuenta)
                            .toList())
                    .orElse(List.of());

            if (numeroCuentaFiltro != null && !cuentasPermitidas.contains(numeroCuentaFiltro)) {
                throw new UnauthorizedOperationException("Acceso denegado: No tienes autorización para consultar los depósitos de esta cuenta.");
            }
            if (cuentasPermitidas.isEmpty()) {
                int size = (filtro.getSize() != null && filtro.getSize() > 0) ? filtro.getSize() : 10;
                return HistorialDepositosResponseDto.builder()
                        .pagina(PaginatedResponse.<DepositoCuentaResponseDto>builder()
                                .contenido(List.of())
                                .paginaActual(0)
                                .tamanoPagina(size)
                                .totalElementos(0)
                                .totalPaginas(0)
                                .esPrimera(true)
                                .esUltima(true)
                                .build())
                        .totalDepositado(BigDecimal.ZERO)
                        .totalOperaciones(0)
                        .promedioDeposito(BigDecimal.ZERO)
                        .build();
            }
        }

        final List<String> cuentasScope = cuentasPermitidas;
        Specification<DepositoCuenta> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();

            if (numeroCuentaFiltro != null) {
                predicates.add(cb.equal(root.get("numeroCuenta"), numeroCuentaFiltro));
            } else if (cuentasScope != null) {
                predicates.add(root.get("numeroCuenta").in(cuentasScope));
            }
            if (filtro.getMontoMin() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("monto"), filtro.getMontoMin()));
            }
            if (filtro.getMontoMax() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("monto"), filtro.getMontoMax()));
            }
            if (filtro.getFechaInicio() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaDeposito"), filtro.getFechaInicio().atStartOfDay()));
            }
            if (filtro.getFechaFin() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaDeposito"), filtro.getFechaFin().atTime(23, 59, 59)));
            }
            if (filtro.getBusqueda() != null && !filtro.getBusqueda().isBlank()) {
                String pattern = "%" + filtro.getBusqueda().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("folio")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("concepto"), "")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        int page = (filtro.getPage() != null && filtro.getPage() >= 0) ? filtro.getPage() : 0;
        int size = (filtro.getSize() != null && filtro.getSize() > 0) ? Math.min(filtro.getSize(), 50) : 10;
        Sort sort = resolverOrdenDepositos(filtro.getOrdenarPor());
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<DepositoCuenta> pagina = depositoCuentaRepository.findAll(spec, pageable);
        List<DepositoCuenta> todosFiltrados = depositoCuentaRepository.findAll(spec);

        BigDecimal totalDepositado = todosFiltrados.stream()
                .map(DepositoCuenta::getMonto)
                .filter(m -> m != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long totalOps = todosFiltrados.size();
        BigDecimal promedio = totalOps > 0
                ? totalDepositado.divide(BigDecimal.valueOf(totalOps), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<DepositoCuentaResponseDto> contenido = pagina.getContent().stream()
                .map(this::mapearDepositoAResponse)
                .toList();

        return HistorialDepositosResponseDto.builder()
                .pagina(PaginatedResponse.<DepositoCuentaResponseDto>builder()
                        .contenido(contenido)
                        .paginaActual(pagina.getNumber())
                        .tamanoPagina(pagina.getSize())
                        .totalElementos(pagina.getTotalElements())
                        .totalPaginas(pagina.getTotalPages())
                        .esPrimera(pagina.isFirst())
                        .esUltima(pagina.isLast())
                        .build())
                .totalDepositado(totalDepositado)
                .totalOperaciones(totalOps)
                .promedioDeposito(promedio)
                .build();
    }

    private Sort resolverOrdenDepositos(String ordenarPor) {
        if (ordenarPor == null || ordenarPor.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "fechaDeposito");
        }
        return switch (ordenarPor.trim().toUpperCase(Locale.ROOT)) {
            case "FECHA_ASC" -> Sort.by(Sort.Direction.ASC, "fechaDeposito");
            case "MONTO_DESC" -> Sort.by(Sort.Direction.DESC, "monto").and(Sort.by(Sort.Direction.DESC, "fechaDeposito"));
            case "MONTO_ASC" -> Sort.by(Sort.Direction.ASC, "monto").and(Sort.by(Sort.Direction.DESC, "fechaDeposito"));
            default -> Sort.by(Sort.Direction.DESC, "fechaDeposito");
        };
    }

    private DepositoCuentaResponseDto mapearDepositoAResponse(DepositoCuenta d) {
        String nombreTitular = null;
        String correoTitular = null;
        try {
            if (d.getCuenta() != null && d.getCuenta().getCliente() != null) {
                Cliente cl = d.getCuenta().getCliente();
                nombreTitular = ((cl.getNombre() != null ? cl.getNombre() : "") + " "
                        + (cl.getApellidoPaterno() != null ? cl.getApellidoPaterno() : "")).trim();
                correoTitular = cl.getCorreoElectronico();
            }
        } catch (Exception ignored) {
        }
        return DepositoCuentaResponseDto.builder()
                .id(d.getId())
                .folio(d.getFolio())
                .numeroCuenta(d.getNumeroCuenta())
                .monto(d.getMonto())
                .saldoAnterior(d.getSaldoAnterior())
                .saldoNuevo(d.getSaldoNuevo())
                .concepto(d.getConcepto())
                .realizadoPor(d.getRealizadoPor())
                .origen(d.getOrigen())
                .fechaDeposito(d.getFechaDeposito())
                .nombreTitular(nombreTitular)
                .correoTitular(correoTitular)
                .build();
    }

    @Override
    @Transactional
    public CuentaResponseDto actualizar(CuentaActualizacionDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal()) && !esAdministrador(auth)) {
            throw new UnauthorizedOperationException("Acceso denegado: Solo un administrador puede ajustar directamente el saldo o estatus de una cuenta.");
        }

        Cuenta cuenta = cuentaRepository.findByNumeroCuenta(dto.getNumeroCuenta())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró una cuenta con número: " + dto.getNumeroCuenta()));

        if (dto.getSaldo() != null && dto.getSaldo().signum() < 0) {
            throw new BusinessRuleException("El saldo no puede ser negativo.");
        }

        if (dto.getSaldo() != null) {
            cuenta.setSaldo(dto.getSaldo());
        }
        if (dto.getEstatus() != null) {
            cuenta.setEstatus(dto.getEstatus());
        }

        return mapearAResponse(cuentaRepository.save(cuenta));
    }

    private Long resolverClienteIdObjetivo(CuentaCreacionRequestDto dto, Authentication auth, boolean esAdmin) {
        Long clienteIdDto = dto != null ? dto.getClienteId() : null;
        if (clienteIdDto != null) {
            return clienteIdDto;
        }
        if (esAdmin) {
            throw new BusinessRuleException("El ID del cliente es obligatorio para crear una cuenta desde administración.");
        }
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new UnauthorizedOperationException("Se requiere una sesión autenticada para abrir una cuenta.");
        }
        return usuarioRepository.findByCorreo(auth.getName())
                .map(Usuario::getCliente)
                .map(Cliente::getId)
                .orElseThrow(() -> new ResourceNotFoundException("Tu usuario no tiene un perfil de cliente asociado."));
    }

    private boolean esAdministrador(Authentication auth) {
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private void validarPropiedadCliente(Cliente cliente, Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        if (cliente == null) {
            throw new UnauthorizedOperationException("No tienes autorización para operar sobre esta cuenta.");
        }
        Usuario usuarioAuth = usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new UnauthorizedOperationException("No tienes autorización para operar sobre esta cuenta."));
        boolean esTitular = usuarioAuth.getCliente() != null
                && usuarioAuth.getCliente().getId() != null
                && usuarioAuth.getCliente().getId().equals(cliente.getId());
        if (!esTitular) {
            throw new UnauthorizedOperationException("Acceso denegado: No tienes autorización para operar sobre cuentas de otro cliente.");
        }
    }

    private String generarNumeroCuentaAleatorio() {
        return String.format("%010d", secureRandom.nextLong(10_000_000_000L));
    }

    private CuentaResponseDto mapearAResponse(Cuenta c) {
        String nombreCliente = "";
        Long clienteId = null;
        if (c.getCliente() != null) {
            clienteId = c.getCliente().getId();
            nombreCliente = c.getCliente().getNombre() + " " + c.getCliente().getApellidoPaterno();
        }
        return CuentaResponseDto.builder()
                .id(c.getId())
                .numeroCuenta(c.getNumeroCuenta())
                .saldo(c.getSaldo())
                .estatus(c.getEstatus())
                .clienteId(clienteId)
                .nombreCliente(nombreCliente)
                .build();
    }
}
