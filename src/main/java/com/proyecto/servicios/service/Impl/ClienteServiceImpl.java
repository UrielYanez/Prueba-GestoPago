package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.DuplicatedResourceException;
import com.proyecto.servicios.exception.InvalidCredentialsException;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.*;
import com.proyecto.servicios.repositorys.postgres.ClienteRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.ClienteService;
import com.proyecto.servicios.service.CodigoPostalService;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
public class ClienteServiceImpl implements ClienteService {

    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");

    private final ClienteRepository clienteRepository;
    private final CuentaRepository cuentaRepository;
    private final UsuarioRepository usuarioRepository;
    private final CodigoPostalService codigoPostalService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public ClienteServiceImpl(ClienteRepository clienteRepository, CuentaRepository cuentaRepository,
                              UsuarioRepository usuarioRepository, CodigoPostalService codigoPostalService,
                              PasswordEncoder passwordEncoder) {
        this.clienteRepository = clienteRepository;
        this.cuentaRepository = cuentaRepository;
        this.usuarioRepository = usuarioRepository;
        this.codigoPostalService = codigoPostalService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public ClienteResponseDto registrarCliente(ClienteRegistroDto dto) {
        normalizarRegistroDto(dto);
        validarRequisitosRegistro(dto);
        autocompletarDireccionDesdeSepomex(dto);

        Usuario usuario = Usuario.builder()
                .correo(dto.getCorreoElectronico())
                .password(passwordEncoder.encode(dto.getPassword()))
                .activo(true)
                .rol(RolEnum.CLIENTE)
                .build();

        // Mapear Domicilio
        Domicilio domicilio = Domicilio.builder()
                .calle(dto.getCalle())
                .numeroExterior(dto.getNumeroExterior())
                .numeroInterior(dto.getNumeroInterior())
                .colonia(dto.getColonia())
                .municipio(dto.getMunicipio())
                .estado(dto.getEstado())
                .codigoPostal(dto.getCodigoPostal())
                .pais(dto.getPais())
                .build();

        // Mapear Cliente
        Cliente cliente = Cliente.builder()
                .nombre(dto.getNombre())
                .segundoNombre(dto.getSegundoNombre())
                .apellidoPaterno(dto.getApellidoPaterno())
                .apellidoMaterno(dto.getApellidoMaterno())
                .fechaNacimiento(dto.getFechaNacimiento())
                .curp(dto.getCurp())
                .rfc(dto.getRfc())
                .sexo(dto.getSexo())
                .nacionalidad(dto.getNacionalidad())
                .estadoCivil(dto.getEstadoCivil())
                .correoElectronico(dto.getCorreoElectronico())
                .telefonoMovil(dto.getTelefonoMovil())
                .telefonoAlternativo(dto.getTelefonoAlternativo())
                .ocupacion(dto.getOcupacion())
                .empresa(dto.getEmpresa())
                .ingresoMensual(dto.getIngresoMensual())
                .activo(true)
                .usuario(usuario)
                .domicilio(domicilio)
                .build();

        usuario.setCliente(cliente);
        cliente = clienteRepository.save(cliente);

        // Crear Cuenta Bancaria con número único de 10 dígitos
        String numeroCuentaUnico = generarNumeroCuentaUnico();
        Cuenta cuenta = Cuenta.builder()
                .numeroCuenta(numeroCuentaUnico)
                .saldo(BigDecimal.ZERO)
                .estatus(EstatusCuenta.ACTIVA)
                .cliente(cliente)
                .build();
        cuentaRepository.save(cuenta);

        return mapearAResponse(cliente);
    }

    private void normalizarRegistroDto(ClienteRegistroDto dto) {
        dto.setNombre(limpiarObligatorio(dto.getNombre()));
        dto.setSegundoNombre(limpiarOpcional(dto.getSegundoNombre()));
        dto.setApellidoPaterno(limpiarObligatorio(dto.getApellidoPaterno()));
        dto.setApellidoMaterno(limpiarObligatorio(dto.getApellidoMaterno()));
        dto.setCurp(dto.getCurp() != null ? dto.getCurp().trim().toUpperCase(java.util.Locale.ROOT) : null);
        dto.setRfc(dto.getRfc() != null ? dto.getRfc().trim().toUpperCase(java.util.Locale.ROOT) : null);
        dto.setCorreoElectronico(dto.getCorreoElectronico() != null ? dto.getCorreoElectronico().trim().toLowerCase(java.util.Locale.ROOT) : null);
        dto.setTelefonoMovil(limpiarObligatorio(dto.getTelefonoMovil()));
        dto.setTelefonoAlternativo(limpiarOpcional(dto.getTelefonoAlternativo()));
        dto.setCalle(limpiarObligatorio(dto.getCalle()));
        dto.setNumeroExterior(limpiarObligatorio(dto.getNumeroExterior()));
        dto.setNumeroInterior(limpiarOpcional(dto.getNumeroInterior()));
        dto.setCodigoPostal(limpiarObligatorio(dto.getCodigoPostal()));
        dto.setColonia(limpiarOpcional(dto.getColonia()));
        dto.setMunicipio(limpiarOpcional(dto.getMunicipio()));
        dto.setEstado(limpiarOpcional(dto.getEstado()));
        dto.setOcupacion(limpiarObligatorio(dto.getOcupacion()));
        dto.setEmpresa(limpiarObligatorio(dto.getEmpresa()));
        if (dto.getNacionalidad() == null) {
            dto.setNacionalidad(NacionalidadEnum.MEXICANA);
        }
        if (dto.getPais() == null) {
            dto.setPais(PaisEnum.MEXICO);
        }
    }

    private void validarRequisitosRegistro(ClienteRegistroDto dto) {
        int edad = Period.between(dto.getFechaNacimiento(), LocalDate.now(ZONA_MX)).getYears();
        if (edad < 18) {
            throw new BusinessRuleException("El cliente debe ser mayor de edad (18 años o más).");
        }
        if (clienteRepository.findByCurp(dto.getCurp()).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un cliente registrado con la CURP: " + dto.getCurp());
        }
        if (clienteRepository.findByRfc(dto.getRfc()).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un cliente registrado con el RFC: " + dto.getRfc());
        }
        if (usuarioRepository.findByCorreoIgnoreCase(dto.getCorreoElectronico()).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un usuario registrado con el correo: " + dto.getCorreoElectronico());
        }
        if (clienteRepository.findByCorreoElectronicoIgnoreCase(dto.getCorreoElectronico()).isPresent()) {
            throw new DuplicatedResourceException("Ya existe un cliente registrado con el correo: " + dto.getCorreoElectronico());
        }
    }

    private void autocompletarDireccionDesdeSepomex(ClienteRegistroDto dto) {
        if (!requiereAutocompletarDireccion(dto) || dto.getCodigoPostal() == null) {
            return;
        }
        try {
            CodigoPostalResponseDto cpInfo = codigoPostalService.consultarPorCp(dto.getCodigoPostal());
            if (esTextoVacio(dto.getColonia()) && cpInfo.getColonias() != null && !cpInfo.getColonias().isEmpty()) {
                dto.setColonia(cpInfo.getColonias().get(0).getNombre());
            }
            if (esTextoVacio(dto.getMunicipio())) {
                dto.setMunicipio(cpInfo.getMunicipio());
            }
            if (esTextoVacio(dto.getEstado())) {
                dto.setEstado(cpInfo.getEstado());
            }
        } catch (Exception ignored) {
        }
    }

    private boolean requiereAutocompletarDireccion(ClienteRegistroDto dto) {
        return esTextoVacio(dto.getColonia()) || esTextoVacio(dto.getMunicipio()) || esTextoVacio(dto.getEstado());
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponseDto obtenerMiPerfil() {
        Usuario usuario = obtenerUsuarioAutenticadoRequerido();
        Cliente cliente = usuario.getCliente();
        if (cliente == null) {
            throw new ResourceNotFoundException("Tu usuario aún no tiene un perfil de cliente asociado.");
        }
        return mapearAResponse(cliente);
    }

    private boolean esTextoVacio(String valor) {
        return valor == null || valor.isBlank();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ÚNICO ENDPOINT DE BÚSQUEDA Y CONSULTA DINÁMICA (Paginada vía @RequestBody)
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ClienteResponseDto> buscar(ClienteBusquedaRequestDto dto) {
        Specification<Cliente> spec = (root, query, cb) -> construirPredicadosBusqueda(dto, root, cb);

        int page = (dto.getPage() != null && dto.getPage() >= 0) ? dto.getPage() : 0;
        int size = (dto.getSize() != null && dto.getSize() > 0) ? dto.getSize() : 10;
        Pageable pageable = PageRequest.of(page, size);

        Page<Cliente> paginaResultados = clienteRepository.findAll(spec, pageable);

        if (paginaResultados.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron clientes con los criterios de búsqueda proporcionados.");
        }

        List<ClienteResponseDto> contenido = paginaResultados.getContent().stream()
                .map(this::mapearAResponse)
                .collect(Collectors.toList());

        return PaginatedResponse.<ClienteResponseDto>builder()
                .contenido(contenido)
                .paginaActual(paginaResultados.getNumber())
                .tamanoPagina(paginaResultados.getSize())
                .totalElementos(paginaResultados.getTotalElements())
                .totalPaginas(paginaResultados.getTotalPages())
                .esPrimera(paginaResultados.isFirst())
                .esUltima(paginaResultados.isLast())
                .build();
    }

    private Predicate construirPredicadosBusqueda(ClienteBusquedaRequestDto dto, Root<Cliente> root, CriteriaBuilder cb) {
        List<Predicate> predicates = new ArrayList<>();
        agregarFiltroIgual(predicates, cb, root, "id", dto.getId());
        agregarFiltroIgual(predicates, cb, root, "activo", dto.getActivo());
        agregarFiltroContieneLower(predicates, cb, root, "nombre", dto.getNombre());
        agregarFiltroContieneLower(predicates, cb, root, "segundoNombre", dto.getSegundoNombre());
        agregarFiltroContieneLower(predicates, cb, root, "apellidoPaterno", dto.getApellidoPaterno());
        agregarFiltroContieneLower(predicates, cb, root, "apellidoMaterno", dto.getApellidoMaterno());
        agregarFiltroContieneLower(predicates, cb, root, "correoElectronico", dto.getCorreo());
        agregarFiltroPrefijoUpper(predicates, cb, root, "curp", dto.getCurp());
        agregarFiltroPrefijoUpper(predicates, cb, root, "rfc", dto.getRfc());
        agregarFiltroRangoFechas(predicates, cb, root, dto);
        agregarFiltroNumeroCuenta(predicates, cb, root, dto.getNumeroCuenta());
        return cb.and(predicates.toArray(new Predicate[0]));
    }

    private void agregarFiltroIgual(List<Predicate> predicates, CriteriaBuilder cb, Root<Cliente> root, String campo, Object valor) {
        if (valor != null) {
            predicates.add(cb.equal(root.get(campo), valor));
        }
    }

    private void agregarFiltroContieneLower(List<Predicate> predicates, CriteriaBuilder cb, Root<Cliente> root, String campo, String valor) {
        if (!esTextoVacio(valor)) {
            predicates.add(cb.like(cb.lower(root.get(campo)), "%" + valor.toLowerCase() + "%"));
        }
    }

    private void agregarFiltroPrefijoUpper(List<Predicate> predicates, CriteriaBuilder cb, Root<Cliente> root, String campo, String valor) {
        if (!esTextoVacio(valor)) {
            predicates.add(cb.like(cb.upper(root.get(campo)), valor.toUpperCase() + "%"));
        }
    }

    private void agregarFiltroRangoFechas(List<Predicate> predicates, CriteriaBuilder cb, Root<Cliente> root, ClienteBusquedaRequestDto dto) {
        if (dto.getFechaInicio() != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("fechaCreacion"), dto.getFechaInicio().atStartOfDay()));
        }
        if (dto.getFechaFin() != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("fechaCreacion"), dto.getFechaFin().atTime(23, 59, 59)));
        }
    }

    private void agregarFiltroNumeroCuenta(List<Predicate> predicates, CriteriaBuilder cb, Root<Cliente> root, String numeroCuenta) {
        if (!esTextoVacio(numeroCuenta)) {
            Join<Cliente, Cuenta> cuentaJoin = root.join("cuentas");
            predicates.add(cb.equal(cuentaJoin.get("numeroCuenta"), numeroCuenta));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ACTUALIZACIÓN PARCIAL (Vía @RequestBody)
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public ClienteResponseDto actualizar(ClienteActualizacionDto dto) {
        Cliente cliente = clienteRepository.findById(dto.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró un cliente con ID: " + dto.getId()));

        validarPropiedadOAdmin(cliente);

        if (Boolean.FALSE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("No se puede modificar un cliente inactivo.");
        }

        actualizarCorreoYSincronizarUsuario(cliente, dto.getCorreoElectronico());
        actualizarDatosPersonales(cliente, dto);
        actualizarDatosDomicilio(cliente.getDomicilio(), dto);

        return mapearAResponse(clienteRepository.save(cliente));
    }

    private void actualizarCorreoYSincronizarUsuario(Cliente cliente, String nuevoCorreoRaw) {
        if (esTextoVacio(nuevoCorreoRaw)) {
            return;
        }
        String nuevoCorreo = nuevoCorreoRaw.trim().toLowerCase(java.util.Locale.ROOT);
        if (nuevoCorreo.equalsIgnoreCase(cliente.getCorreoElectronico())) {
            return;
        }
        clienteRepository.findByCorreoElectronicoIgnoreCase(nuevoCorreo)
                .filter(c -> !c.getId().equals(cliente.getId()))
                .ifPresent(c -> {
                    throw new DuplicatedResourceException("Ya existe otro cliente registrado con el correo: " + nuevoCorreo);
                });
        usuarioRepository.findByCorreoIgnoreCase(nuevoCorreo)
                .filter(u -> cliente.getUsuario() == null || !u.getId().equals(cliente.getUsuario().getId()))
                .ifPresent(u -> {
                    throw new DuplicatedResourceException("Ya existe un usuario registrado con el correo: " + nuevoCorreo);
                });
        cliente.setCorreoElectronico(nuevoCorreo);
        if (cliente.getUsuario() != null) {
            cliente.getUsuario().setCorreo(nuevoCorreo);
            cliente.getUsuario().setSessionIdActivo(null);
            cliente.getUsuario().setPlataformaActiva(null);
            cliente.getUsuario().setFechaExpiracionSesion(null);
        }
    }

    private void actualizarDatosPersonales(Cliente cliente, ClienteActualizacionDto dto) {
        asignarTextoObligatorio(dto.getNombre(), cliente::setNombre);
        asignarTextoOpcional(dto.getSegundoNombre(), cliente::setSegundoNombre);
        asignarTextoObligatorio(dto.getApellidoPaterno(), cliente::setApellidoPaterno);
        asignarTextoObligatorio(dto.getApellidoMaterno(), cliente::setApellidoMaterno);
        asignarTextoObligatorio(dto.getTelefonoMovil(), cliente::setTelefonoMovil);
        asignarTextoOpcional(dto.getTelefonoAlternativo(), cliente::setTelefonoAlternativo);
        asignarTextoObligatorio(dto.getOcupacion(), cliente::setOcupacion);
        asignarTextoObligatorio(dto.getEmpresa(), cliente::setEmpresa);
        asignarSiNoNulo(dto.getIngresoMensual(), cliente::setIngresoMensual);
    }

    private void actualizarDatosDomicilio(Domicilio dom, ClienteActualizacionDto dto) {
        if (dom == null) {
            return;
        }
        asignarTextoObligatorio(dto.getCalle(), dom::setCalle);
        asignarTextoObligatorio(dto.getNumeroExterior(), dom::setNumeroExterior);
        asignarTextoOpcional(dto.getNumeroInterior(), dom::setNumeroInterior);
        asignarTextoObligatorio(dto.getColonia(), dom::setColonia);
        asignarTextoObligatorio(dto.getMunicipio(), dom::setMunicipio);
        asignarTextoObligatorio(dto.getEstado(), dom::setEstado);
        asignarTextoObligatorio(dto.getCodigoPostal(), dom::setCodigoPostal);
    }

    private String limpiarObligatorio(String valor) {
        return valor != null ? valor.trim() : null;
    }

    private String limpiarOpcional(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void asignarTextoObligatorio(String valor, Consumer<String> setter) {
        if (valor != null) {
            String trimmed = valor.trim();
            if (trimmed.isEmpty()) {
                throw new BusinessRuleException("Los campos obligatorios del perfil no pueden contener únicamente espacios en blanco.");
            }
            setter.accept(trimmed);
        }
    }

    private void asignarTextoOpcional(String valor, Consumer<String> setter) {
        if (valor != null) {
            setter.accept(limpiarOpcional(valor));
        }
    }

    private <T> void asignarSiNoNulo(T valor, Consumer<T> setter) {
        if (valor != null) {
            setter.accept(valor);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // BAJA LÓGICA (Vía @RequestBody)
    // ─────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void desactivar(ClienteBajaRequestDto dto) {
        Cliente cliente = clienteRepository.findById(dto.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró un cliente con ID: " + dto.getId()));

        validarPropiedadOAdmin(cliente);

        if (Boolean.FALSE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("El cliente ya se encuentra inactivo.");
        }

        cliente.setActivo(false);
        if (cliente.getUsuario() != null) {
            cliente.getUsuario().setActivo(false);
            cliente.getUsuario().setSessionIdActivo(null);
            cliente.getUsuario().setPlataformaActiva(null);
            cliente.getUsuario().setFechaExpiracionSesion(null);
        }
        if (cliente.getCuentas() != null) {
            cliente.getCuentas().forEach(c -> c.setEstatus(EstatusCuenta.INACTIVA));
        }

        clienteRepository.save(cliente);
    }

    private Usuario obtenerUsuarioAutenticadoRequerido() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null || "anonymousUser".equals(auth.getPrincipal())) {
            throw new InvalidCredentialsException("Se requiere una sesión autenticada para consultar o modificar este perfil.");
        }
        return usuarioRepository.findByCorreoIgnoreCase(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado."));
    }

    private void validarPropiedadOAdmin(Cliente clienteObjetivo) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (esAdmin) {
            return;
        }
        Usuario usuarioAuth = usuarioRepository.findByCorreoIgnoreCase(auth.getName())
                .orElseThrow(() -> new UnauthorizedOperationException("No tienes autorización para operar sobre este cliente."));
        boolean esTitular = usuarioAuth.getCliente() != null
                && usuarioAuth.getCliente().getId() != null
                && usuarioAuth.getCliente().getId().equals(clienteObjetivo.getId());
        if (!esTitular) {
            throw new UnauthorizedOperationException("Acceso denegado: No tienes autorización para modificar o consultar el perfil de otro cliente.");
        }
    }

    @Override
    @Transactional
    public void reactivar(ReactivacionDto dto) {
        String correo = dto.getCorreo().trim().toLowerCase(java.util.Locale.ROOT);
        String curp = dto.getCurp().trim().toUpperCase(java.util.Locale.ROOT);
        String rfc = dto.getRfc().trim().toUpperCase(java.util.Locale.ROOT);

        Cliente cliente = clienteRepository.findByCorreoElectronicoIgnoreCase(correo)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró un cliente con el correo proporcionado."));

        if (Boolean.TRUE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("El cliente ya se encuentra activo.");
        }

        if (cliente.getUsuario() == null || !passwordEncoder.matches(dto.getPassword(), cliente.getUsuario().getPassword())) {
            throw new com.proyecto.servicios.exception.InvalidCredentialsException("La contraseña es incorrecta.");
        }

        if (!cliente.getCurp().equalsIgnoreCase(curp) ||
            !cliente.getRfc().equalsIgnoreCase(rfc) ||
            !cliente.getFechaNacimiento().equals(dto.getFechaNacimiento())) {
            throw new BusinessRuleException("Los datos de seguridad (CURP, RFC o Fecha de Nacimiento) no coinciden.");
        }

        cliente.setActivo(true);
        if (cliente.getUsuario() != null) {
            cliente.getUsuario().setActivo(true);
        }
        if (cliente.getCuentas() != null) {
            cliente.getCuentas().forEach(c -> c.setEstatus(EstatusCuenta.ACTIVA));
        }

        clienteRepository.save(cliente);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────────────────────────────────
    private ClienteResponseDto mapearAResponse(Cliente c) {
        ClienteResponseDto.ClienteResponseDtoBuilder builder = ClienteResponseDto.builder()
                .id(c.getId())
                .nombre(c.getNombre())
                .segundoNombre(c.getSegundoNombre())
                .apellidoPaterno(c.getApellidoPaterno())
                .apellidoMaterno(c.getApellidoMaterno())
                .fechaNacimiento(c.getFechaNacimiento())
                .curp(c.getCurp())
                .rfc(c.getRfc())
                .sexo(c.getSexo())
                .nacionalidad(c.getNacionalidad())
                .estadoCivil(c.getEstadoCivil())
                .correoElectronico(c.getCorreoElectronico())
                .telefonoMovil(c.getTelefonoMovil())
                .telefonoAlternativo(c.getTelefonoAlternativo())
                .ocupacion(c.getOcupacion())
                .empresa(c.getEmpresa())
                .ingresoMensual(c.getIngresoMensual())
                .activo(c.getActivo());

        if (c.getDomicilio() != null) {
            Domicilio d = c.getDomicilio();
            builder.calle(d.getCalle())
                   .numeroExterior(d.getNumeroExterior())
                   .numeroInterior(d.getNumeroInterior())
                   .colonia(d.getColonia())
                   .municipio(d.getMunicipio())
                   .estado(d.getEstado())
                   .codigoPostal(d.getCodigoPostal());
        }

        if (c.getCuentas() != null) {
            builder.cuentas(c.getCuentas().stream().map(cu ->
                    CuentaResponseDto.builder()
                            .id(cu.getId())
                            .numeroCuenta(cu.getNumeroCuenta())
                            .saldo(cu.getSaldo())
                            .estatus(cu.getEstatus())
                            .clienteId(c.getId())
                            .nombreCliente(c.getNombre() + " " + c.getApellidoPaterno())
                            .build()
            ).collect(Collectors.toList()));
        }

        return builder.build();
    }

    private String generarNumeroCuentaUnico() {
        String cuentaStr = String.format("%010d", secureRandom.nextLong(10_000_000_000L));
        while (cuentaRepository.findByNumeroCuenta(cuentaStr).isPresent()) {
            cuentaStr = String.format("%010d", secureRandom.nextLong(10_000_000_000L));
        }
        return cuentaStr;
    }
}
