package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.client.GestoPagoTransactionClient;
import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.entity.postgres.*;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.exception.DuplicatedResourceException;
import com.proyecto.servicios.exception.ProviderTimeoutException;
import com.proyecto.servicios.exception.ResourceNotFoundException;
import com.proyecto.servicios.exception.UnauthorizedOperationException;
import com.proyecto.servicios.model.ComprobantePagoResponseDto;
import com.proyecto.servicios.model.ConciliarPagoRequestDto;
import com.proyecto.servicios.model.HistorialPagosRequestDto;
import com.proyecto.servicios.model.ItemCarritoPagoDto;
import com.proyecto.servicios.model.PaginatedResponse;
import com.proyecto.servicios.model.ProcesarCarritoRequestDto;
import com.proyecto.servicios.model.ProcesarPagoRequestDto;
import com.proyecto.servicios.model.ResultadoCarritoPagoResponseDto;
import com.proyecto.servicios.model.SolicitudPinRequestDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxPayload;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResponseXml;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.repositorys.postgres.CarritoItemRepository;
import com.proyecto.servicios.repositorys.postgres.ConfirmacionPinRepository;
import com.proyecto.servicios.repositorys.postgres.CuentaRepository;
import com.proyecto.servicios.repositorys.postgres.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.postgres.UsuarioRepository;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.GestoPagoTokenService;
import com.proyecto.servicios.service.PagoService;
import com.proyecto.servicios.util.AesEncryptionUtil;
import com.proyecto.servicios.util.TotpUtil;
import feign.RetryableException;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Unmarshaller;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.StringReader;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Slf4j
public class PagoServiceImpl implements PagoService {

    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");
    private static final BigDecimal MONTO_MINIMO_SERVICIO_VARIABLE = new BigDecimal("5.00");
    private static final BigDecimal MONTO_MAXIMO_SERVICIO_VARIABLE = new BigDecimal("25000.00");
    private static final int VENTANA_IDEMPOTENCIA_SEGUNDOS = 60;
    private static final Set<String> CATEGORIAS_RECARGA_TELEFONICA = Set.of("1", "2", "3", "4", "6", "12", "13", "17");

    private final CuentaRepository cuentaRepository;
    private final ConfirmacionPinRepository confirmacionPinRepository;
    private final TransaccionPagoRepository transaccionPagoRepository;
    private final CatProductMongoRepository catProductMongoRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final AesEncryptionUtil aesEncryptionUtil;
    private final GestoPagoTransactionClient transactionClient;
    private final GestoPagoTokenService gestoPagoTokenService;
    private final UsuarioRepository usuarioRepository;

    private TotpUtil totpUtil = new TotpUtil();
    private TransactionTemplate transactionTemplate;
    private CarritoItemRepository carritoItemRepository;

    @Autowired(required = false)
    public void setCarritoItemRepository(CarritoItemRepository carritoItemRepository) {
        this.carritoItemRepository = carritoItemRepository;
    }

    @Autowired(required = false)
    public void setTotpUtil(TotpUtil totpUtil) {
        if (totpUtil != null) {
            this.totpUtil = totpUtil;
        }
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            this.transactionTemplate = new TransactionTemplate(transactionManager);
            this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        }
    }

    @Value("${gestopago.auth.id-distribuidor:83}")
    private Integer idDistribuidor;

    @Value("${gestopago.auth.codigo-dispositivo:GPS83-TPV-17}")
    private String codigoDispositivo;

    @Value("${gestopago.tx.api-key:YSX1HpAFum4TpCecyFBxs4eIjAlbhKqK6fpcSQp8}")
    private String apiKey;

    @Value("${gestopago.tx.unidad:083}")
    private String defaultUnidad;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    @Transactional
    public void solicitarPin(SolicitudPinRequestDto request) {
        log.info("Solicitud de PIN para la cuenta: {}, monto: {}", request.getNumeroCuenta(), request.getMonto());

        Cuenta cuenta = cuentaRepository.findByNumeroCuenta(request.getNumeroCuenta())
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada con número: " + request.getNumeroCuenta()));

        validarCuentaYClienteAutorizado(cuenta);

        if (cuenta.getSaldo().compareTo(request.getMonto()) < 0) {
            throw new BusinessRuleException("Saldo insuficiente en la cuenta para realizar esta operación.");
        }

        Cliente cliente = cuenta.getCliente();
        if (cliente == null || cliente.getCorreoElectronico() == null || cliente.getCorreoElectronico().isBlank()) {
            throw new BusinessRuleException("El titular de la cuenta no tiene un correo electrónico registrado para recibir el PIN.");
        }

        LocalDateTime ahora = LocalDateTime.now(ZONA_MX);
        confirmacionPinRepository.findTopByCuentaIdOrderByFechaCreacionDesc(cuenta.getId())
                .ifPresent(ultimoPin -> {
                    if (ultimoPin.getFechaCreacion() != null
                            && ultimoPin.getFechaCreacion().plusSeconds(30).isAfter(ahora)) {
                        throw new BusinessRuleException("Por favor espera al menos 30 segundos antes de solicitar un nuevo PIN.");
                    }
                });

        confirmacionPinRepository.invalidarPinesAnteriores(cuenta.getId());

        int pinNumero = 100_000 + secureRandom.nextInt(900_000);
        String pinTexto = String.valueOf(pinNumero);

        ConfirmacionPin nuevoPin = ConfirmacionPin.builder()
                .cuenta(cuenta)
                .pinHash(passwordEncoder.encode(pinTexto))
                .fechaExpiracion(ahora.plusMinutes(5))
                .utilizado(false)
                .intentos(0)
                .fechaCreacion(ahora)
                .build();

        confirmacionPinRepository.save(nuevoPin);
        log.info("PIN OTP generado y almacenado de forma segura para la cuenta {}: [PROTEGIDO]", cuenta.getNumeroCuenta());

        String concepto = (request.getConcepto() != null && !request.getConcepto().isBlank())
                ? request.getConcepto().trim()
                : "Pago de Servicio";

        emailService.enviarPinTransaccion(
                cliente.getCorreoElectronico(),
                cliente.getNombre() + (cliente.getApellidoPaterno() != null ? " " + cliente.getApellidoPaterno() : ""),
                pinTexto,
                request.getMonto(),
                concepto
        );
    }

    @Override
    public ComprobantePagoResponseDto procesarPago(ProcesarPagoRequestDto request) {
        log.info("Iniciando procesamiento de pago para cuenta: {}, producto: {}, servicio: {}, monto: {}",
                request.getNumeroCuenta(), request.getIdProducto(), request.getIdServicio(), request.getPrecio());

        validarBanderaObligatoria(request);
        int idProductoInt = parsearIdentificadorNumerico(request.getIdProducto());
        int idServicioInt = parsearIdentificadorNumerico(request.getIdServicio());

        Optional<CatProductMongo> productOpt = obtenerYValidarProductoCatalogo(request);
        boolean isGiftCard = productOpt
                .map(p -> "10".equals(p.getIdCatTipoServicio()) || "11".equals(p.getIdCatTipoServicio()))
                .orElse(false);

        String upc = generarUpc();
        String horaLocal = LocalDateTime.now(ZONA_MX).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String unidad = obtenerUnidadDistribuidor(request.getDistribuidor());

        GestoPagoTxPayload payload = construirPayloadPago(
                request, idProductoInt, idServicioInt, isGiftCard, horaLocal, upc, unidad
        );

        TransaccionPago txReservada = ejecutarEnTransaccion(() -> reservarSaldoYRegistrarEnProceso(
                request, upc, horaLocal, unidad, productOpt.orElse(null)
        ));

        String signed = aesEncryptionUtil.encryptPayload(payload);
        String random = String.valueOf(System.currentTimeMillis());
        GestoPagoToken tokenEntity = obtenerTokenGestoPago();

        String xmlResponse = invocarSendTxConManejoDeErrores(
                request, txReservada, upc, random, signed, tokenEntity.getToken()
        );

        GestoPagoTxResponseXml responseXml = parsearXmlOCompensar(request, txReservada, xmlResponse);

        log.info("Resultado de GestoPago para UPC {}. Código: {}, Mensaje: {}, ID_TX: {}, PIN GiftCard: {}",
                upc,
                responseXml.getCodigo(),
                responseXml.getTexto(),
                responseXml.getIdTx(),
                responseXml.getPinGiftCard() != null ? "[PROTEGIDO]" : "N/A");

        return resolverResultadoSendTx(request, txReservada, upc, responseXml);
    }

    @Override
    public ResultadoCarritoPagoResponseDto procesarCarrito(ProcesarCarritoRequestDto request) {
        int totalUnidades = request.getItems().stream()
                .mapToInt(item -> item.getCantidad() != null ? item.getCantidad() : 1)
                .sum();
        if (totalUnidades < 1 || totalUnidades > 25) {
            throw new BusinessRuleException("El lote debe incluir entre 1 y 25 unidades en total.");
        }

        List<ItemValidadoCarrito> itemsValidados = new ArrayList<>();
        BigDecimal totalRequerido = BigDecimal.ZERO;
        for (ItemCarritoPagoDto item : request.getItems()) {
            ProcesarPagoRequestDto dtoBase = ProcesarPagoRequestDto.builder()
                    .numeroCuenta(request.getNumeroCuenta())
                    .idServicio(item.getIdServicio())
                    .idProducto(item.getIdProducto())
                    .precio(item.getPrecio())
                    .distribuidor(item.getDistribuidor())
                    .bandera(item.getBandera())
                    .telefono(item.getTelefono())
                    .referencia(item.getReferencia())
                    .pin(request.getPin())
                    .build();
            validarBanderaObligatoria(dtoBase);
            int idProductoInt = parsearIdentificadorNumerico(dtoBase.getIdProducto());
            int idServicioInt = parsearIdentificadorNumerico(dtoBase.getIdServicio());
            Optional<CatProductMongo> productOpt = obtenerYValidarProductoCatalogo(dtoBase);
            boolean isGiftCard = productOpt
                    .map(p -> "10".equals(p.getIdCatTipoServicio()) || "11".equals(p.getIdCatTipoServicio()))
                    .orElse(false);
            int cantidad = item.getCantidad() != null ? item.getCantidad() : 1;
            if (productOpt.isPresent() && !isGiftCard && cantidad > 1) {
                throw new BusinessRuleException("Las recargas y pagos de servicios solo permiten 1 unidad por operación para evitar cargos duplicados.");
            }
            construirPayloadPago(dtoBase, idProductoInt, idServicioInt, isGiftCard, "20260101000000", "UPC0", obtenerUnidadDistribuidor(dtoBase.getDistribuidor()));

            totalRequerido = totalRequerido.add(item.getPrecio().multiply(BigDecimal.valueOf(cantidad)));
            itemsValidados.add(new ItemValidadoCarrito(dtoBase, idProductoInt, idServicioInt, isGiftCard, productOpt.orElse(null), cantidad));
        }

        final BigDecimal montoTotalFinal = totalRequerido;
        ejecutarEnTransaccion(() -> {
            Cuenta cuenta = obtenerCuentaConBloqueoPesimista(request.getNumeroCuenta());
            validarCuentaYClienteAutorizado(cuenta);
            if (cuenta.getSaldo().compareTo(montoTotalFinal) < 0) {
                throw new BusinessRuleException(String.format(
                        "Saldo insuficiente. Saldo disponible: $%.2f, Total del carrito: $%.2f",
                        cuenta.getSaldo(), montoTotalFinal
                ));
            }
            validarCodigoAuthenticatorPago(cuenta, request.getPin());
            return true;
        });

        List<ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto> resultados = new ArrayList<>();
        int totalExitosos = 0;
        int totalRechazados = 0;
        int totalPendientes = 0;
        BigDecimal montoCobrado = BigDecimal.ZERO;
        BigDecimal montoReembolsado = BigDecimal.ZERO;
        int consecutivo = 0;

        for (ItemValidadoCarrito validado : itemsValidados) {
            for (int u = 1; u <= validado.cantidad(); u++) {
                consecutivo++;
                String upc = generarUpcUnicoLote(consecutivo);
                String horaLocal = LocalDateTime.now(ZONA_MX).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
                String unidad = obtenerUnidadDistribuidor(validado.dtoBase().getDistribuidor());
                ProcesarPagoRequestDto unidadDto = ProcesarPagoRequestDto.builder()
                        .numeroCuenta(request.getNumeroCuenta())
                        .idServicio(validado.dtoBase().getIdServicio())
                        .idProducto(validado.dtoBase().getIdProducto())
                        .precio(validado.dtoBase().getPrecio())
                        .distribuidor(validado.dtoBase().getDistribuidor())
                        .bandera(validado.dtoBase().getBandera())
                        .telefono(validado.dtoBase().getTelefono())
                        .referencia(validado.dtoBase().getReferencia())
                        .pin(request.getPin())
                        .idOperacionCliente(UUID.randomUUID().toString())
                        .build();

                String nomProd = validado.catProduct() != null ? validado.catProduct().getProducto() : "Producto #" + validado.idProductoInt();
                String nomServ = validado.catProduct() != null ? validado.catProduct().getServicio() : "Servicio";
                String leyendaProd = normalizarTextoOpcional(validado.catProduct() != null ? validado.catProduct().getLegend() : null);

                try {
                    TransaccionPago txReservada = ejecutarEnTransaccion(() -> reservarSaldoUnidadLote(
                            unidadDto, upc, horaLocal, unidad, validado.catProduct()
                    ));
                    GestoPagoTxPayload payload = construirPayloadPago(
                            unidadDto, validado.idProductoInt(), validado.idServicioInt(), validado.isGiftCard(), horaLocal, upc, unidad
                    );
                    String signed = aesEncryptionUtil.encryptPayload(payload);
                    String random = String.valueOf(System.currentTimeMillis());
                    GestoPagoToken tokenEntity = obtenerTokenGestoPago();

                    String xmlResponse = invocarSendTxConManejoDeErrores(
                            unidadDto, txReservada, upc, random, signed, tokenEntity.getToken()
                    );
                    GestoPagoTxResponseXml responseXml = parsearXmlOCompensar(unidadDto, txReservada, xmlResponse);
                    ComprobantePagoResponseDto comp = resolverResultadoSendTx(unidadDto, txReservada, upc, responseXml);

                    totalExitosos++;
                    montoCobrado = montoCobrado.add(unidadDto.getPrecio());
                    resultados.add(ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto.builder()
                            .idProducto(unidadDto.getIdProducto())
                            .nombreProducto(nomProd)
                            .nombreServicio(nomServ)
                            .indiceUnidad(u)
                            .monto(unidadDto.getPrecio())
                            .estado(EstadoTransaccion.EXITOSA.name())
                            .upc(comp.getUpc())
                            .numAutorizacion(comp.getNumAutorizacion())
                            .pinGiftCard(comp.getPinGiftCard())
                            .mensaje("Operación realizada con éxito")
                            .reembolsado(false)
                            .leyendaProducto(comp.getLeyendaProducto() != null ? comp.getLeyendaProducto() : leyendaProd)
                            .build());
                } catch (ProviderTimeoutException tex) {
                    totalPendientes++;
                    resultados.add(ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto.builder()
                            .idProducto(unidadDto.getIdProducto())
                            .nombreProducto(nomProd)
                            .nombreServicio(nomServ)
                            .indiceUnidad(u)
                            .monto(unidadDto.getPrecio())
                            .estado(EstadoTransaccion.PENDIENTE_CONCILIACION.name())
                            .upc(upc)
                            .mensaje("El proveedor tardó demasiado en responder. Puedes conciliarla en tu historial.")
                            .reembolsado(false)
                            .leyendaProducto(leyendaProd)
                            .build());
                } catch (Exception ex) {
                    totalRechazados++;
                    montoReembolsado = montoReembolsado.add(unidadDto.getPrecio());
                    resultados.add(ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto.builder()
                            .idProducto(unidadDto.getIdProducto())
                            .nombreProducto(nomProd)
                            .nombreServicio(nomServ)
                            .indiceUnidad(u)
                            .monto(unidadDto.getPrecio())
                            .estado(EstadoTransaccion.RECHAZADA.name())
                            .upc(upc)
                            .mensaje(ex.getMessage())
                            .reembolsado(true)
                            .leyendaProducto(leyendaProd)
                            .build());
                }
            }
        }

        BigDecimal saldoFinal = cuentaRepository.findByNumeroCuenta(request.getNumeroCuenta())
                .map(Cuenta::getSaldo)
                .orElse(BigDecimal.ZERO);

        limpiarCarritoPostPago(itemsValidados, resultados);

        return ResultadoCarritoPagoResponseDto.builder()
                .numeroCuenta(request.getNumeroCuenta())
                .totalSolicitados(totalUnidades)
                .totalExitosos(totalExitosos)
                .totalRechazados(totalRechazados)
                .totalPendientes(totalPendientes)
                .montoCobrado(montoCobrado)
                .montoReembolsado(montoReembolsado)
                .nuevoSaldoCuenta(saldoFinal)
                .resultados(resultados)
                .build();
    }

    private record ItemValidadoCarrito(
            ProcesarPagoRequestDto dtoBase,
            int idProductoInt,
            int idServicioInt,
            boolean isGiftCard,
            CatProductMongo catProduct,
            int cantidad
    ) {}

    private void limpiarCarritoPostPago(
            List<ItemValidadoCarrito> itemsValidados,
            List<ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto> resultados
    ) {
        if (carritoItemRepository == null || itemsValidados.isEmpty() || resultados.isEmpty()) {
            return;
        }
        Optional<String> correoOpt = obtenerCorreoAutenticado();
        if (correoOpt.isEmpty()) {
            return;
        }
        List<String> exitososIds = itemsValidados.stream()
                .map(it -> it.dtoBase().getIdProducto())
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .filter(idProd -> {
                    List<ResultadoCarritoPagoResponseDto.ResultadoItemCarritoDto> unidades = resultados.stream()
                            .filter(r -> idProd.equals(r.getIdProducto()))
                            .toList();
                    return !unidades.isEmpty() && unidades.stream()
                            .allMatch(u -> EstadoTransaccion.EXITOSA.name().equals(u.getEstado()));
                })
                .toList();
        if (exitososIds.isEmpty()) {
            return;
        }
        try {
            ejecutarEnTransaccion(() -> {
                usuarioRepository.findByCorreo(correoOpt.get().trim())
                        .or(() -> usuarioRepository.findByCorreoIgnoreCase(correoOpt.get().trim()))
                        .ifPresent(usuario -> carritoItemRepository.deleteByUsuarioIdAndIdProductoIn(usuario.getId(), exitososIds));
                return true;
            });
        } catch (Exception ex) {
            log.warn("No se pudo limpiar los productos pagados del carrito en BD: {}", ex.getMessage());
        }
    }

    private String generarUpcUnicoLote(int consecutivo) {
        String ts = String.valueOf(System.currentTimeMillis());
        String sufijo = ts.length() > 10 ? ts.substring(ts.length() - 10) : ts;
        return "UPC" + sufijo + String.format("%02d", consecutivo);
    }

    private TransaccionPago reservarSaldoUnidadLote(
            ProcesarPagoRequestDto request,
            String upc,
            String horaLocal,
            String unidad,
            CatProductMongo catProduct
    ) {
        Cuenta cuenta = obtenerCuentaConBloqueoPesimista(request.getNumeroCuenta());
        validarCuentaYClienteAutorizado(cuenta);
        if (cuenta.getSaldo().compareTo(request.getPrecio()) < 0) {
            throw new BusinessRuleException("Saldo insuficiente para continuar con la unidad del lote.");
        }
        cuenta.setSaldo(cuenta.getSaldo().subtract(request.getPrecio()));
        cuentaRepository.save(cuenta);

        TransaccionPago transaccion = TransaccionPago.builder()
                .cuenta(cuenta)
                .idServicio(request.getIdServicio().trim())
                .idProducto(request.getIdProducto().trim())
                .nombreProducto(catProduct != null ? catProduct.getProducto() : null)
                .nombreServicio(catProduct != null ? catProduct.getServicio() : null)
                .leyendaProducto(normalizarTextoOpcional(catProduct != null ? catProduct.getLegend() : null))
                .telefono(normalizarTextoOpcional(request.getTelefono()))
                .referencia(normalizarTextoOpcional(request.getReferencia()))
                .bandera(request.getBandera())
                .monto(request.getPrecio())
                .upc(upc)
                .idOperacionCliente(request.getIdOperacionCliente())
                .horaLocal(horaLocal)
                .distribuidor(unidad)
                .estado(EstadoTransaccion.EN_PROCESO)
                .fechaTransaccion(LocalDateTime.now(ZONA_MX))
                .build();
        TransaccionPago guardada = transaccionPagoRepository.save(transaccion);
        return guardada != null ? guardada : transaccion;
    }

    private void validarBanderaObligatoria(ProcesarPagoRequestDto request) {
        if (request.getBandera() == null) {
            throw new BusinessRuleException("La bandera de tipo de operación es obligatoria (true para Recarga, false para Servicio/Tarjeta de Regalo).");
        }
    }

    private int parsearIdentificadorNumerico(String valor) {
        try {
            return Integer.parseInt(valor.trim());
        } catch (Exception e) {
            throw new BusinessRuleException("Los campos 'idProducto' e 'idServicio' deben ser identificadores numéricos válidos.", e);
        }
    }

    private Optional<CatProductMongo> obtenerYValidarProductoCatalogo(ProcesarPagoRequestDto request) {
        Optional<CatProductMongo> productOpt = catProductMongoRepository.findByIdProducto(request.getIdProducto().trim());
        if (productOpt.isPresent()) {
            validarProductoYPrecioContraCatalogo(productOpt.get(), request);
        } else if (catProductMongoRepository.count() > 0) {
            throw new ResourceNotFoundException("El producto con ID '" + request.getIdProducto() + "' no existe en el catálogo autorizado de GestoPago.");
        }
        return productOpt;
    }

    private String obtenerUnidadDistribuidor(String distribuidor) {
        return (distribuidor != null && !distribuidor.isBlank()) ? distribuidor.trim() : defaultUnidad;
    }

    private String generarUpc() {
        String ts = String.valueOf(System.currentTimeMillis());
        String sufijo = ts.length() > 12 ? ts.substring(ts.length() - 12) : ts;
        return "UPC" + sufijo;
    }

    private GestoPagoTxPayload construirPayloadPago(
            ProcesarPagoRequestDto request,
            int idProductoInt,
            int idServicioInt,
            boolean isGiftCard,
            String horaLocal,
            String upc,
            String unidad
    ) {
        String telefonoGestoPago;
        String referenciaGestoPago;
        BigDecimal montoGestoPago;

        if (Boolean.TRUE.equals(request.getBandera())) {
            if (request.getTelefono() == null || !request.getTelefono().matches("^\\d{10}$")) {
                throw new BusinessRuleException("Para recargas telefónicas (bandera=true), el campo 'telefono' es obligatorio y debe tener exactamente 10 dígitos numéricos.");
            }
            telefonoGestoPago = request.getTelefono().trim();
            referenciaGestoPago = null;
            montoGestoPago = null;
        } else if (isGiftCard) {
            log.info("Producto {} identificado como Tarjeta de Regalo / Entretenimiento. Configurando formato GiftCard GestoPago.",
                    request.getIdProducto());
            telefonoGestoPago = "#1111111111";
            referenciaGestoPago = null;
            montoGestoPago = null;
        } else {
            if (request.getReferencia() == null || request.getReferencia().trim().isEmpty()) {
                throw new BusinessRuleException("Para pagos de servicios (bandera=false), el campo 'referencia' es obligatorio (número de recibo, contrato o código de barras).");
            }
            referenciaGestoPago = request.getReferencia().trim();
            telefonoGestoPago = (request.getTelefono() != null && !request.getTelefono().isBlank())
                    ? request.getTelefono().trim()
                    : "1111111111";
            montoGestoPago = request.getPrecio();
        }

        return GestoPagoTxPayload.builder()
                .idProducto(idProductoInt)
                .idServicio(idServicioInt)
                .referencia(referenciaGestoPago)
                .telefono(telefonoGestoPago)
                .montoPago(montoGestoPago)
                .horaLocal(horaLocal)
                .upc(upc)
                .unidad(unidad)
                .build();
    }

    private String invocarSendTxConManejoDeErrores(
            ProcesarPagoRequestDto request,
            TransaccionPago txReservada,
            String upc,
            String random,
            String signed,
            String token
    ) {
        log.info("Enviando transacción sendTx a GestoPago para UPC: {} (Bandera: {})", upc, request.getBandera());
        try {
            String xmlResponse = transactionClient.sendTx("Bearer " + token, apiKey, random, signed);
            log.info("Respuesta XML recibida de GestoPago para UPC {}: {}", upc, sanitizarXmlParaLog(xmlResponse));
            return xmlResponse;
        } catch (Exception e) {
            if (esExcepcionDeTimeout(e)) {
                log.error("Timeout detectado en sendTx para UPC: {}. Marcando transacción como PENDIENTE_CONCILIACION sin reembolso prematuro.", upc);
                ejecutarEnTransaccion(() -> marcarPendienteConciliacion(
                        txReservada,
                        "82",
                        "Tiempo de espera agotado al comunicar con el proveedor. Pendiente de conciliación."
                ));
                throw new ProviderTimeoutException(
                        "Tiempo de espera agotado al procesar con el proveedor. La operación con UPC '" + upc
                                + "' quedó en estado PENDIENTE_CONCILIACION. Por seguridad no reintente el pago sin antes verificar su estado en /pagos/conciliar.",
                        e
                );
            }
            log.error("Fallo de comunicación con GestoPago sendTx para UPC {}: {}", upc, e.getMessage());
            TransaccionPago rejectedTx = ejecutarEnTransaccion(() -> compensarSaldoYRechazarTransaccion(
                    txReservada,
                    request.getNumeroCuenta(),
                    request.getPrecio(),
                    "ERR_COM",
                    "El proveedor externo rechazó o no pudo recibir la comunicación."
            ));
            enviarCorreoComprobanteSiAplica(rejectedTx);
            throw new BusinessRuleException("No fue posible completar la comunicación con el proveedor de pagos. El saldo retenido ha sido reembolsado íntegramente a su cuenta.", e);
        }
    }

    private GestoPagoTxResponseXml parsearXmlOCompensar(
            ProcesarPagoRequestDto request,
            TransaccionPago txReservada,
            String xmlResponse
    ) {
        try {
            return parseResponseXml(xmlResponse);
        } catch (BusinessRuleException ex) {
            TransaccionPago rejectedTx = ejecutarEnTransaccion(() -> compensarSaldoYRechazarTransaccion(
                    txReservada,
                    request.getNumeroCuenta(),
                    request.getPrecio(),
                    "ERR_XML",
                    "Respuesta XML inválida del proveedor"
            ));
            enviarCorreoComprobanteSiAplica(rejectedTx);
            throw ex;
        }
    }

    private ComprobantePagoResponseDto resolverResultadoSendTx(
            ProcesarPagoRequestDto request,
            TransaccionPago txReservada,
            String upc,
            GestoPagoTxResponseXml responseXml
    ) {
        if (responseXml.isTimeoutProveedor()) {
            log.warn("GestoPago reportó código 82 (Timeout) para UPC: {}. Pasando a PENDIENTE_CONCILIACION.", upc);
            ejecutarEnTransaccion(() -> marcarPendienteConciliacion(
                    txReservada,
                    responseXml.getCodigo(),
                    responseXml.getTexto()
            ));
            throw new ProviderTimeoutException(
                    "El proveedor reportó tiempo de espera agotado (Código: 82). La transacción con UPC '" + upc
                            + "' quedó en estado PENDIENTE_CONCILIACION. Consulte /pagos/conciliar para verificar si fue aplicada."
            );
        }

        if (!responseXml.isExitoso()) {
            TransaccionPago rejectedTx = ejecutarEnTransaccion(() -> compensarSaldoYRechazarTransaccion(
                    txReservada,
                    request.getNumeroCuenta(),
                    request.getPrecio(),
                    responseXml.getCodigo(),
                    responseXml.getTexto()
            ));
            enviarCorreoComprobanteSiAplica(rejectedTx);
            String mensajeUsuario = mapearMensajeRechazoProveedor(responseXml.getCodigo(), responseXml.getTexto());
            throw new BusinessRuleException(mensajeUsuario);
        }

        TransaccionPago savedTx = ejecutarEnTransaccion(() -> confirmarTransaccionExitosa(txReservada, responseXml));
        enviarCorreoComprobanteSiAplica(savedTx);
        return construirComprobanteDto(savedTx);
    }

    @Override
    @Transactional
    public ComprobantePagoResponseDto conciliarPago(ConciliarPagoRequestDto request) {
        TransaccionPago transaccion = buscarTransaccionParaConciliar(request);
        String upc = transaccion.getUpc();
        log.info("Iniciando conciliación de pago con GestoPago (confirmTx.do) para UPC: {}", upc);

        Cuenta cuenta = transaccion.getCuenta();
        validarCuentaYClienteAutorizado(cuenta);

        if (transaccion.getEstado() == EstadoTransaccion.EXITOSA) {
            log.info("La transacción con UPC {} ya se encuentra en estado EXITOSA.", upc);
            return construirComprobanteDto(transaccion);
        }

        if (transaccion.getEstado() == EstadoTransaccion.RECHAZADA) {
            throw new BusinessRuleException("La transacción con UPC '" + upc + "' ya fue conciliada previamente como RECHAZADA y el saldo fue reintegrado a la cuenta.");
        }

        GestoPagoTxPayload payload = construirPayloadConciliacion(transaccion);
        String signed = aesEncryptionUtil.encryptPayload(payload);
        String random = String.valueOf(System.currentTimeMillis());
        GestoPagoToken tokenEntity = obtenerTokenGestoPago();

        String xmlResponse = invocarConfirmTx(upc, tokenEntity.getToken(), random, signed);
        GestoPagoTxResponseXml responseXml = parseResponseXml(xmlResponse);

        if (responseXml.isConfirmadoExitoso()) {
            log.info("Conciliación exitosa (Código {}) para UPC {}: La operación sí fue aplicada por GestoPago.", responseXml.getCodigo(), upc);
            TransaccionPago savedTx = ejecutarEnTransaccion(() -> confirmarTransaccionExitosa(transaccion, responseXml));
            enviarCorreoComprobanteSiAplica(savedTx);
            return construirComprobanteDto(savedTx);
        }

        if (responseXml.isNoAplicada()) {
            log.info("Conciliación completada (Código 70) para UPC {}: La operación NO fue aplicada por GestoPago. Reintegrando saldo a cuenta {}.",
                    upc, cuenta.getNumeroCuenta());
            TransaccionPago rejectedTx = ejecutarEnTransaccion(() -> compensarSaldoYRechazarTransaccion(
                    transaccion,
                    cuenta.getNumeroCuenta(),
                    transaccion.getMonto(),
                    responseXml.getCodigo(),
                    responseXml.getTexto()
            ));
            enviarCorreoComprobanteSiAplica(rejectedTx);
            return construirComprobanteDto(rejectedTx);
        }

        throw new BusinessRuleException("El proveedor aún no reporta un estado definitivo para el UPC '" + upc + "': "
                + responseXml.getTexto() + " (Código: " + responseXml.getCodigo() + ")");
    }

    private TransaccionPago buscarTransaccionParaConciliar(ConciliarPagoRequestDto request) {
        if (request != null && request.getUpc() != null && !request.getUpc().isBlank()) {
            String upc = request.getUpc().trim();
            return transaccionPagoRepository.findByUpcWithCuentaAndCliente(upc)
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró ninguna transacción registrada con el UPC: " + upc));
        }
        if (request != null && request.getIdOperacionCliente() != null && !request.getIdOperacionCliente().isBlank()) {
            String idOp = request.getIdOperacionCliente().trim();
            return transaccionPagoRepository.findByIdOperacionClienteWithCuentaAndCliente(idOp)
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró ninguna transacción registrada con idOperacionCliente: " + idOp));
        }
        throw new BusinessRuleException("Debe proporcionar el 'upc' o el 'idOperacionCliente' para conciliar la operación.");
    }

    private String invocarConfirmTx(String upc, String token, String random, String signed) {
        try {
            String xmlResponse = transactionClient.confirmTx("Bearer " + token, apiKey, random, signed);
            log.info("Respuesta XML de confirmTx.do para UPC {}: {}", upc, sanitizarXmlParaLog(xmlResponse));
            return xmlResponse;
        } catch (Exception e) {
            log.error("Error al consultar confirmTx.do para UPC {}: {}", upc, e.getMessage());
            throw new ProviderTimeoutException("No fue posible obtener respuesta del servicio de conciliación confirmTx.do. Intente más tarde.", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ComprobantePagoResponseDto> consultarHistorialExitoso(HistorialPagosRequestDto request) {
        String correoCliente = resolverCorreoClienteAutenticado();
        HistorialPagosRequestDto filtro = request != null ? request : new HistorialPagosRequestDto();
        String numeroCuenta = (filtro.getNumeroCuenta() != null && !filtro.getNumeroCuenta().isBlank())
                ? filtro.getNumeroCuenta().trim()
                : null;

        int page = (filtro.getPage() != null && filtro.getPage() >= 0) ? filtro.getPage() : 0;
        int size = (filtro.getSize() != null && filtro.getSize() > 0) ? filtro.getSize() : 10;
        Pageable pageable = PageRequest.of(page, size);

        Page<TransaccionPago> pagina;
        String estadoRaw = filtro.getEstado();
        if (estadoRaw != null && "TODOS".equalsIgnoreCase(estadoRaw.trim())) {
            pagina = transaccionPagoRepository.findHistorialPorCorreoClienteTodos(
                    correoCliente,
                    numeroCuenta,
                    pageable
            );
        } else {
            EstadoTransaccion estadoFiltro = resolverEstadoHistorial(estadoRaw);
            pagina = transaccionPagoRepository.findHistorialPorCorreoCliente(
                    correoCliente,
                    numeroCuenta,
                    estadoFiltro,
                    pageable
            );
        }

        List<ComprobantePagoResponseDto> contenido = pagina.getContent().stream()
                .map(this::construirComprobanteDto)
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

    private EstadoTransaccion resolverEstadoHistorial(String estadoRaw) {
        if (estadoRaw == null || estadoRaw.isBlank()) {
            return EstadoTransaccion.EXITOSA;
        }
        try {
            return EstadoTransaccion.valueOf(estadoRaw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Estado de historial no válido: " + estadoRaw);
        }
    }

    private String resolverCorreoClienteAutenticado() {
        String correoAuth = obtenerCorreoAutenticado()
                .orElseThrow(() -> new UnauthorizedOperationException("Se requiere una sesión autenticada para consultar el historial de operaciones."));

        if (usuarioRepository != null) {
            return usuarioRepository.findByCorreo(correoAuth)
                    .map(Usuario::getCliente)
                    .map(Cliente::getCorreoElectronico)
                    .filter(c -> !c.isBlank())
                    .orElse(correoAuth);
        }
        return correoAuth;
    }

    private GestoPagoTxPayload construirPayloadConciliacion(TransaccionPago transaccion) {
        boolean isGiftCard = catProductMongoRepository.findByIdProducto(transaccion.getIdProducto())
                .map(p -> "10".equals(p.getIdCatTipoServicio()) || "11".equals(p.getIdCatTipoServicio()))
                .orElse(false);

        String telefonoGestoPago;
        String referenciaGestoPago;
        BigDecimal montoGestoPago;

        if (Boolean.TRUE.equals(transaccion.getBandera())) {
            telefonoGestoPago = transaccion.getTelefono();
            referenciaGestoPago = null;
            montoGestoPago = null;
        } else if (isGiftCard) {
            telefonoGestoPago = "#1111111111";
            referenciaGestoPago = null;
            montoGestoPago = null;
        } else {
            referenciaGestoPago = transaccion.getReferencia();
            telefonoGestoPago = (transaccion.getTelefono() != null && !transaccion.getTelefono().isBlank())
                    ? transaccion.getTelefono().trim()
                    : "1111111111";
            montoGestoPago = transaccion.getMonto();
        }

        String horaLocal = (transaccion.getHoraLocal() != null && !transaccion.getHoraLocal().isBlank())
                ? transaccion.getHoraLocal()
                : transaccion.getFechaTransaccion().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        return GestoPagoTxPayload.builder()
                .idProducto(Integer.parseInt(transaccion.getIdProducto().trim()))
                .idServicio(Integer.parseInt(transaccion.getIdServicio().trim()))
                .referencia(referenciaGestoPago)
                .telefono(telefonoGestoPago)
                .montoPago(montoGestoPago)
                .horaLocal(horaLocal)
                .upc(transaccion.getUpc())
                .unidad(transaccion.getDistribuidor())
                .build();
    }

    private void validarProductoYPrecioContraCatalogo(CatProductMongo catProduct, ProcesarPagoRequestDto request) {
        if (catProduct.getStatus() != null && catProduct.getStatus() != ProductStatusEnum.ACTIVE) {
            throw new BusinessRuleException("El producto '" + catProduct.getProducto() + "' no se encuentra activo o disponible para venta.");
        }

        if (catProduct.getIdServicio() != null && !catProduct.getIdServicio().trim().equals(request.getIdServicio().trim())) {
            throw new BusinessRuleException(String.format(
                    "Inconsistencia de catálogo: El idServicio enviado (%s) no corresponde al servicio oficial (%s) del producto '%s'.",
                    request.getIdServicio(), catProduct.getIdServicio(), catProduct.getProducto()
            ));
        }

        validarBanderaContraCategoria(catProduct, request.getBandera());
        validarMontoContraCatalogo(catProduct, request.getPrecio());
    }

    private void validarBanderaContraCategoria(CatProductMongo catProduct, Boolean bandera) {
        String catTipo = catProduct.getIdCatTipoServicio();
        boolean noEsRecarga = "2".equals(catProduct.getTipoFront()) || "10".equals(catTipo) || "11".equals(catTipo);
        if (Boolean.TRUE.equals(bandera) && noEsRecarga) {
            throw new BusinessRuleException("El producto '" + catProduct.getProducto() + "' no corresponde a una recarga telefónica (bandera=true).");
        }
        if (Boolean.FALSE.equals(bandera) && catTipo != null && CATEGORIAS_RECARGA_TELEFONICA.contains(catTipo.trim())) {
            throw new BusinessRuleException("El producto '" + catProduct.getProducto() + "' es una recarga telefónica y debe enviarse con bandera=true.");
        }
    }

    private void validarMontoContraCatalogo(CatProductMongo catProduct, BigDecimal precioSolicitado) {
        boolean esMontoVariable = "2".equals(catProduct.getTipoFront())
                || (catProduct.getPrecio() != null && Double.compare(catProduct.getPrecio(), 0.0) == 0);

        if (esMontoVariable) {
            BigDecimal minPermitido = (catProduct.getPrecio() != null && catProduct.getPrecio() > 0)
                    ? BigDecimal.valueOf(catProduct.getPrecio())
                    : MONTO_MINIMO_SERVICIO_VARIABLE;
            if (precioSolicitado.compareTo(minPermitido) < 0 || precioSolicitado.compareTo(MONTO_MAXIMO_SERVICIO_VARIABLE) > 0) {
                throw new BusinessRuleException(String.format(
                        "El monto solicitado ($%.2f) para el servicio '%s' está fuera de los límites permitidos ($%.2f - $%.2f).",
                        precioSolicitado, catProduct.getProducto(), minPermitido, MONTO_MAXIMO_SERVICIO_VARIABLE
                ));
            }
            return;
        }

        if (catProduct.getPrecio() != null && catProduct.getPrecio() > 0) {
            BigDecimal precioOficial = BigDecimal.valueOf(catProduct.getPrecio());
            if (precioSolicitado.compareTo(precioOficial) != 0) {
                throw new BusinessRuleException(String.format(
                        "Monto inválido o manipulado: El precio enviado ($%.2f) no coincide con el precio oficial en catálogo ($%.2f) para '%s'.",
                        precioSolicitado, precioOficial, catProduct.getProducto()
                ));
            }
        }
    }

    private TransaccionPago reservarSaldoYRegistrarEnProceso(
            ProcesarPagoRequestDto request,
            String upc,
            String horaLocal,
            String unidad,
            CatProductMongo catProduct
    ) {
        Cuenta cuenta = obtenerCuentaConBloqueoPesimista(request.getNumeroCuenta());
        validarCuentaYClienteAutorizado(cuenta);

        String idOpCliente = normalizarTextoOpcional(request.getIdOperacionCliente());
        validarIdOperacionClienteUnico(idOpCliente);

        String telNorm = normalizarTextoOpcional(request.getTelefono());
        String refNorm = normalizarTextoOpcional(request.getReferencia());
        validarAusenciaDuplicadosRecientes(cuenta.getNumeroCuenta(), request, telNorm, refNorm);

        if (cuenta.getSaldo().compareTo(request.getPrecio()) < 0) {
            throw new BusinessRuleException(String.format(
                    "Saldo insuficiente. Saldo disponible: $%.2f, Monto requerido: $%.2f",
                    cuenta.getSaldo(), request.getPrecio()
            ));
        }

        validarCodigoAuthenticatorPago(cuenta, request.getPin());

        cuenta.setSaldo(cuenta.getSaldo().subtract(request.getPrecio()));
        cuentaRepository.save(cuenta);
        log.info("Saldo reservado exitosamente en cuenta {}. Saldo tras reserva: ${}", cuenta.getNumeroCuenta(), cuenta.getSaldo());

        TransaccionPago transaccion = TransaccionPago.builder()
                .cuenta(cuenta)
                .idServicio(request.getIdServicio().trim())
                .idProducto(request.getIdProducto().trim())
                .nombreProducto(catProduct != null ? catProduct.getProducto() : null)
                .nombreServicio(catProduct != null ? catProduct.getServicio() : null)
                .leyendaProducto(normalizarTextoOpcional(catProduct != null ? catProduct.getLegend() : null))
                .telefono(telNorm)
                .referencia(refNorm)
                .bandera(request.getBandera())
                .monto(request.getPrecio())
                .upc(upc)
                .idOperacionCliente(idOpCliente)
                .horaLocal(horaLocal)
                .distribuidor(unidad)
                .estado(EstadoTransaccion.EN_PROCESO)
                .fechaTransaccion(LocalDateTime.now(ZONA_MX))
                .build();

        TransaccionPago guardada = transaccionPagoRepository.save(transaccion);
        return guardada != null ? guardada : transaccion;
    }

    private String normalizarTextoOpcional(String valor) {
        return (valor != null && !valor.isBlank()) ? valor.trim() : null;
    }

    private void validarIdOperacionClienteUnico(String idOpCliente) {
        if (idOpCliente == null) {
            return;
        }
        Optional<TransaccionPago> existente = transaccionPagoRepository.findByIdOperacionCliente(idOpCliente);
        if (existente.isPresent()) {
            TransaccionPago tx = existente.get();
            throw new DuplicatedResourceException(
                    "La operación con idOperacionCliente '" + idOpCliente + "' ya fue registrada previamente con UPC '"
                            + tx.getUpc() + "' y estado " + tx.getEstado() + ". Consulte /pagos/conciliar para verificar su resultado."
            );
        }
    }

    private void validarAusenciaDuplicadosRecientes(
            String numeroCuenta,
            ProcesarPagoRequestDto request,
            String telNorm,
            String refNorm
    ) {
        boolean duplicada = transaccionPagoRepository.existeTransaccionDuplicadaReciente(
                numeroCuenta,
                request.getIdProducto().trim(),
                request.getPrecio(),
                telNorm,
                refNorm,
                List.of(EstadoTransaccion.EN_PROCESO, EstadoTransaccion.EXITOSA, EstadoTransaccion.PENDIENTE_CONCILIACION),
                LocalDateTime.now(ZONA_MX).minusSeconds(VENTANA_IDEMPOTENCIA_SEGUNDOS)
        );

        if (duplicada) {
            throw new DuplicatedResourceException(
                    "Operación duplicada detectada: Ya existe una transacción idéntica en curso o procesada en los últimos "
                            + VENTANA_IDEMPOTENCIA_SEGUNDOS + " segundos para esta cuenta y destino."
            );
        }
    }

    private void validarCodigoAuthenticatorPago(Cuenta cuenta, String codigoIngresado) {
        String correo = obtenerCorreoAutenticado().orElseGet(() -> {
            Cliente cl = obtenerClienteTitularSeguro(cuenta);
            return cl != null ? cl.getCorreoElectronico() : null;
        });

        if (correo == null || correo.isBlank() || usuarioRepository == null) {
            throw new BusinessRuleException("No se pudo verificar la identidad del usuario para validar Google Authenticator.");
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findByCorreoIgnoreCase(correo);
        if (usuarioOpt.isEmpty()) {
            usuarioOpt = usuarioRepository.findByCorreo(correo);
        }

        Usuario usuario = usuarioOpt.orElseThrow(() ->
                new BusinessRuleException("No se encontró la configuración de seguridad del usuario para autorizar el pago."));

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UnauthorizedOperationException("El usuario autenticado se encuentra inactivo.");
        }

        if (usuario.getTotpSecret() == null || usuario.getTotpSecret().isBlank()) {
            throw new BusinessRuleException("Tu cuenta no tiene configurado Google Authenticator (2FA). Configúralo desde tu perfil para autorizar pagos.");
        }

        String codigoLimpio = codigoIngresado != null ? codigoIngresado.trim() : "";
        if (!totpUtil.verificarCodigo(usuario.getTotpSecret(), codigoLimpio)) {
            throw new BusinessRuleException("El código de Google Authenticator es incorrecto o ha expirado. Verifica el código actual en tu aplicación.");
        }
    }

    private TransaccionPago confirmarTransaccionExitosa(TransaccionPago transaccion, GestoPagoTxResponseXml responseXml) {
        TransaccionPago tx = (transaccion.getId() != null)
                ? transaccionPagoRepository.findById(transaccion.getId()).orElse(transaccion)
                : transaccion;
        tx.setEstado(EstadoTransaccion.EXITOSA);
        tx.setIdTxProveedor(truncarSeguro(responseXml.getIdTx(), 100));
        tx.setNumAutorizacion(truncarSeguro(responseXml.getNumAutorizacion(), 100));
        tx.setCodigoRespuesta(truncarSeguro(responseXml.getCodigo(), 20));
        tx.setMensajeRespuesta(sanitizarTextoProveedor(responseXml.getCodigo(), responseXml.getTexto()));
        tx.setSaldoProveedor(responseXml.getSaldo());
        tx.setPinGiftCard(truncarSeguro(responseXml.getPinGiftCard(), 250));
        TransaccionPago saved = transaccionPagoRepository.save(tx);
        TransaccionPago resultado = saved != null ? saved : tx;
        inicializarCuentaYClienteEnTransaccion(resultado);
        return resultado;
    }

    private TransaccionPago compensarSaldoYRechazarTransaccion(
            TransaccionPago transaccion,
            String numeroCuenta,
            BigDecimal montoReembolso,
            String codigo,
            String mensaje
    ) {
        Cuenta cuenta = obtenerCuentaConBloqueoPesimista(numeroCuenta);
        cuenta.setSaldo(cuenta.getSaldo().add(montoReembolso));
        cuentaRepository.save(cuenta);
        log.info("Compensación aplicada: Reintegrados ${} a la cuenta {}. Saldo restaurado: ${}",
                montoReembolso, cuenta.getNumeroCuenta(), cuenta.getSaldo());

        TransaccionPago tx = (transaccion.getId() != null)
                ? transaccionPagoRepository.findById(transaccion.getId()).orElse(transaccion)
                : transaccion;
        tx.setCuenta(cuenta);
        tx.setEstado(EstadoTransaccion.RECHAZADA);
        tx.setCodigoRespuesta(truncarSeguro(codigo, 20));
        tx.setMensajeRespuesta(sanitizarTextoProveedor(codigo, mensaje));
        TransaccionPago saved = transaccionPagoRepository.save(tx);
        TransaccionPago resultado = saved != null ? saved : tx;
        inicializarCuentaYClienteEnTransaccion(resultado);
        return resultado;
    }

    private TransaccionPago marcarPendienteConciliacion(TransaccionPago transaccion, String codigo, String mensaje) {
        TransaccionPago tx = (transaccion.getId() != null)
                ? transaccionPagoRepository.findById(transaccion.getId()).orElse(transaccion)
                : transaccion;
        tx.setEstado(EstadoTransaccion.PENDIENTE_CONCILIACION);
        tx.setCodigoRespuesta(truncarSeguro(codigo, 20));
        tx.setMensajeRespuesta(sanitizarTextoProveedor(codigo, mensaje));
        TransaccionPago saved = transaccionPagoRepository.save(tx);
        return saved != null ? saved : tx;
    }

    private Cuenta obtenerCuentaConBloqueoPesimista(String numeroCuenta) {
        Optional<Cuenta> cuentaLocked = cuentaRepository.findByNumeroCuentaForUpdate(numeroCuenta);
        if (cuentaLocked.isPresent()) {
            return cuentaLocked.get();
        }
        return cuentaRepository.findByNumeroCuenta(numeroCuenta)
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada con número: " + numeroCuenta));
    }

    private void validarCuentaYClienteAutorizado(Cuenta cuenta) {
        if (cuenta.getEstatus() != EstatusCuenta.ACTIVA) {
            throw new BusinessRuleException("La cuenta se encuentra inactiva o bloqueada. Estatus: " + cuenta.getEstatus());
        }

        Cliente cliente = cuenta.getCliente();
        if (cliente != null && Boolean.FALSE.equals(cliente.getActivo())) {
            throw new BusinessRuleException("El cliente titular de la cuenta se encuentra inactivo.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            return;
        }

        Optional<String> correoAutenticadoOpt = obtenerCorreoAutenticado();
        if (correoAutenticadoOpt.isEmpty() || cliente == null) {
            return;
        }

        String correoAutenticado = correoAutenticadoOpt.get();
        if (!esTitularAutorizado(cliente, correoAutenticado)) {
            log.warn("Intento de operación no autorizada: El usuario '{}' intentó operar sobre la cuenta '{}' de otro titular.",
                    correoAutenticado, cuenta.getNumeroCuenta());
            throw new UnauthorizedOperationException("Acceso denegado: No tienes autorización para realizar operaciones sobre la cuenta solicitada.");
        }
    }

    private Optional<String> obtenerCorreoAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal() == null || "anonymousUser".equals(auth.getPrincipal())) {
            return Optional.empty();
        }
        String correo = auth.getName();
        return (correo != null && !correo.isBlank()) ? Optional.of(correo) : Optional.empty();
    }

    private boolean esTitularAutorizado(Cliente cliente, String correoAutenticado) {
        if (cliente.getCorreoElectronico() != null && cliente.getCorreoElectronico().equalsIgnoreCase(correoAutenticado)) {
            return true;
        }
        if (usuarioRepository == null) {
            return false;
        }
        return usuarioRepository.findByCorreo(correoAutenticado)
                .map(usuario -> {
                    if (Boolean.FALSE.equals(usuario.getActivo())) {
                        throw new UnauthorizedOperationException("El usuario autenticado se encuentra inactivo.");
                    }
                    return usuario.getCliente() != null
                            && usuario.getCliente().getId() != null
                            && usuario.getCliente().getId().equals(cliente.getId());
                })
                .orElse(false);
    }

    private GestoPagoToken obtenerTokenGestoPago() {
        return gestoPagoTokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                .orElseGet(() -> {
                    log.info("Token GestoPago no encontrado en BD. Renovando antes de enviar transacción...");
                    gestoPagoTokenService.renovarToken();
                    return gestoPagoTokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                            .orElseThrow(() -> new BusinessRuleException("No fue posible obtener un token de autenticación con el proveedor"));
                });
    }

    private void enviarCorreoComprobanteSiAplica(TransaccionPago tx) {
        try {
            Cuenta cuentaCargada = resolverCuentaConClienteSegura(tx.getCuenta());
            if (cuentaCargada != null) {
                tx.setCuenta(cuentaCargada);
            }
            if ((tx.getLeyendaProducto() == null || tx.getLeyendaProducto().isBlank()) && tx.getIdProducto() != null) {
                catProductMongoRepository.findByIdProducto(tx.getIdProducto())
                        .map(CatProductMongo::getLegend)
                        .map(this::normalizarTextoOpcional)
                        .ifPresent(tx::setLeyendaProducto);
            }
            Cliente titular = obtenerClienteTitularSeguro(tx.getCuenta());
            if (titular != null && titular.getCorreoElectronico() != null && !titular.getCorreoElectronico().isBlank()) {
                String nombreCompleto = ((titular.getNombre() != null ? titular.getNombre() : "") + " "
                        + (titular.getApellidoPaterno() != null ? titular.getApellidoPaterno() : "")).trim();
                String nombreFinal = nombreCompleto.isBlank() ? "Cliente" : nombreCompleto;
                emailService.enviarComprobantePago(titular.getCorreoElectronico(), nombreFinal, tx);
                log.info("Comprobante de pago enviado exitosamente por correo a: {}", titular.getCorreoElectronico());
            } else {
                log.warn("No se pudo obtener el correo del titular para la transacción UPC: {}", tx.getUpc());
            }
        } catch (Exception e) {
            log.error("No fue posible enviar el comprobante de pago por correo al titular: {}", e.getMessage(), e);
        }
    }

    private void inicializarCuentaYClienteEnTransaccion(TransaccionPago tx) {
        if (tx == null) {
            return;
        }
        try {
            Cuenta cuenta = tx.getCuenta();
            if (cuenta != null) {
                cuenta.getNumeroCuenta();
                cuenta.getSaldo();
                Cliente cliente = cuenta.getCliente();
                if (cliente != null) {
                    cliente.getCorreoElectronico();
                    cliente.getNombre();
                    cliente.getApellidoPaterno();
                }
            }
        } catch (Exception e) {
            log.debug("No fue posible pre-inicializar cuenta/cliente dentro de la transacción: {}", e.getMessage());
        }
    }

    private Cuenta resolverCuentaConClienteSegura(Cuenta cuenta) {
        if (cuenta == null) {
            return null;
        }
        try {
            if (cuenta.getNumeroCuenta() != null && extraerClienteDirecto(cuenta) != null) {
                return cuenta;
            }
        } catch (Exception ex) {
            log.debug("Cuenta en estado lazy/detached, se recargará con titular: {}", ex.getMessage());
        }
        if (cuenta.getId() != null) {
            return cuentaRepository.findByIdWithCliente(cuenta.getId())
                    .or(() -> cuentaRepository.findById(cuenta.getId()))
                    .orElse(cuenta);
        }
        return cuenta;
    }

    private Cliente obtenerClienteTitularSeguro(Cuenta cuenta) {
        if (cuenta == null) {
            return null;
        }
        Cliente cl = extraerClienteDirecto(cuenta);
        if (cl != null && cl.getCorreoElectronico() != null) {
            return cl;
        }
        if (cuenta.getId() != null) {
            return cuentaRepository.findByIdWithCliente(cuenta.getId())
                    .or(() -> cuentaRepository.findById(cuenta.getId()))
                    .map(Cuenta::getCliente)
                    .orElse(null);
        }
        return null;
    }

    private Cliente extraerClienteDirecto(Cuenta cuenta) {
        try {
            Cliente cl = cuenta.getCliente();
            if (cl != null) {
                cl.getCorreoElectronico();
                cl.getNombre();
            }
            return cl;
        } catch (Exception e) {
            log.debug("Cliente en estado lazy/detached, se consultará desde repositorio: {}", e.getMessage());
            return null;
        }
    }

    private ComprobantePagoResponseDto construirComprobanteDto(TransaccionPago tx) {
        Cuenta cuentaResuelta = resolverCuentaSegura(tx.getCuenta());
        String numCuenta = cuentaResuelta != null ? cuentaResuelta.getNumeroCuenta() : null;
        BigDecimal saldo = cuentaResuelta != null ? cuentaResuelta.getSaldo() : null;

        String nombreProd = tx.getNombreProducto();
        String nombreServ = tx.getNombreServicio();
        String leyendaProd = normalizarTextoOpcional(tx.getLeyendaProducto());
        if ((nombreProd == null || nombreServ == null || leyendaProd == null) && tx.getIdProducto() != null) {
            Optional<CatProductMongo> catOpt = catProductMongoRepository.findByIdProducto(tx.getIdProducto());
            if (catOpt.isPresent()) {
                nombreProd = nombreProd != null ? nombreProd : catOpt.get().getProducto();
                nombreServ = nombreServ != null ? nombreServ : catOpt.get().getServicio();
                if (leyendaProd == null) {
                    leyendaProd = normalizarTextoOpcional(catOpt.get().getLegend());
                }
            }
        }

        String codigoSanitizado = sanitizarCodigoRespuesta(tx.getCodigoRespuesta());
        String mensajeSanitizado = sanitizarMensajeRespuesta(tx.getMensajeRespuesta(), tx.getCodigoRespuesta());
        Cliente titular = obtenerClienteTitularSeguro(cuentaResuelta);
        String correoTitular = titular != null ? titular.getCorreoElectronico() : null;
        String nombreTitular = null;
        if (titular != null) {
            String nombreCompleto = ((titular.getNombre() != null ? titular.getNombre() : "") + " "
                    + (titular.getApellidoPaterno() != null ? titular.getApellidoPaterno() : "")).trim();
            nombreTitular = nombreCompleto.isBlank() ? null : nombreCompleto;
        }

        return ComprobantePagoResponseDto.builder()
                .transaccionId(tx.getId())
                .numeroCuenta(numCuenta)
                .idProducto(tx.getIdProducto())
                .nombreProducto(nombreProd)
                .idServicio(tx.getIdServicio())
                .nombreServicio(nombreServ)
                .idTxProveedor(tx.getIdTxProveedor())
                .numAutorizacion(tx.getNumAutorizacion())
                .upc(tx.getUpc())
                .idOperacionCliente(tx.getIdOperacionCliente())
                .bandera(tx.getBandera())
                .telefono(tx.getTelefono())
                .referencia(tx.getReferencia())
                .pinGiftCard(tx.getPinGiftCard())
                .monto(tx.getMonto())
                .nuevoSaldoCuenta(saldo)
                .codigoRespuesta(codigoSanitizado)
                .mensajeRespuesta(mensajeSanitizado)
                .estadoTransaccion(tx.getEstado() != null ? tx.getEstado().name() : EstadoTransaccion.EXITOSA.name())
                .fechaTransaccion(tx.getFechaTransaccion())
                .correoTitular(correoTitular)
                .nombreTitular(nombreTitular)
                .leyendaProducto(leyendaProd)
                .build();
    }

    private Cuenta resolverCuentaSegura(Cuenta cuenta) {
        if (cuenta == null) {
            return null;
        }
        try {
            if (cuenta.getNumeroCuenta() != null) {
                return cuenta;
            }
        } catch (Exception ex) {
            log.warn("Cuenta en estado lazy/detached al construir comprobante, consultando BD: {}", ex.getMessage());
        }
        if (cuenta.getId() != null) {
            return cuentaRepository.findById(cuenta.getId()).orElse(null);
        }
        return null;
    }

    private String sanitizarCodigoRespuesta(String codigo) {
        if ("01".equals(codigo)) {
            return "APROBADO";
        }
        if ("06".equals(codigo)) {
            return "CONCILIADO_APROBADO";
        }
        if ("70".equals(codigo) || "55".equals(codigo) || "-1".equals(codigo) || "ERR_COM".equals(codigo) || "ERR_XML".equals(codigo)) {
            return "RECHAZADO";
        }
        return (codigo != null && !codigo.isBlank()) ? codigo : "APROBADO";
    }

    private String sanitizarMensajeRespuesta(String mensaje, String codigo) {
        if ("01".equals(codigo) || "06".equals(codigo)) {
            return "Operación realizada con éxito";
        }
        if ("55".equals(codigo) || (mensaje != null && (mensaje.contains("validIPS") || mensaje.contains("lista blanca") || mensaje.contains("IP")))) {
            return "El servicio no está disponible temporalmente.";
        }
        if ("70".equals(codigo)) {
            return "El proveedor no pudo aplicar la operación.";
        }
        if ("ERR_COM".equals(codigo) || "ERR_XML".equals(codigo)) {
            return "No fue posible conectar con el proveedor del servicio.";
        }
        if (mensaje != null && !mensaje.isBlank()) {
            return sanitizarTextoProveedor(codigo, mensaje);
        }
        return "Operación procesada";
    }

    private String mapearMensajeRechazoProveedor(String codigo, String texto) {
        return sanitizarTextoProveedor(codigo, texto);
    }

    private String sanitizarTextoProveedor(String codigo, String textoRaw) {
        if ("55".equals(codigo)) {
            return "El servicio no está disponible temporalmente. Intenta de nuevo más tarde.";
        }
        if ("70".equals(codigo)) {
            return "El proveedor no pudo aplicar la operación.";
        }
        if ("82".equals(codigo)) {
            return "El proveedor tardó demasiado en responder.";
        }
        if ("ERR_COM".equals(codigo) || "ERR_XML".equals(codigo)) {
            return "No fue posible conectar con el proveedor del servicio.";
        }
        if (textoRaw == null || textoRaw.isBlank()) {
            return "No fue posible completar la operación con el proveedor.";
        }
        String colapsado = textoRaw.replaceAll("\\s+", " ").trim();
        boolean contieneVolcadoInterno = colapsado.contains("validIPS")
                || colapsado.contains("validationCompleted=")
                || colapsado.contains("codigoDispositivo=")
                || colapsado.contains("isValid=false")
                || colapsado.contains("{")
                || colapsado.contains("Exception")
                || colapsado.contains("Socket")
                || colapsado.contains("SQL")
                || colapsado.contains("Feign")
                || colapsado.contains("http://")
                || colapsado.contains("https://");
        if (contieneVolcadoInterno) {
            return "El servicio no está disponible temporalmente. Intenta de nuevo más tarde.";
        }
        return truncarSeguro(colapsado, 180);
    }

    private String truncarSeguro(String valor, int maxLen) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    private <T> T ejecutarEnTransaccion(Supplier<T> action) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> action.get());
        }
        return action.get();
    }

    private boolean esExcepcionDeTimeout(Throwable e) {
        Throwable actual = e;
        while (actual != null) {
            if (actual instanceof SocketTimeoutException
                    || actual instanceof TimeoutException
                    || actual instanceof RetryableException) {
                return true;
            }
            String msg = actual.getMessage();
            if (msg != null && (msg.toLowerCase().contains("timed out") || msg.toLowerCase().contains("timeout"))) {
                return true;
            }
            actual = actual.getCause();
        }
        return false;
    }

    private String sanitizarXmlParaLog(String xml) {
        if (xml == null) {
            return "null";
        }
        return xml.replaceAll("(?i)<PIN>.*?</PIN>", "<PIN>[PROTEGIDO]</PIN>");
    }

    private GestoPagoTxResponseXml parseResponseXml(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new BusinessRuleException("El proveedor respondió con una cadena vacía");
        }
        try {
            JAXBContext context = JAXBContext.newInstance(GestoPagoTxResponseXml.class);
            Unmarshaller unmarshaller = context.createUnmarshaller();
            return (GestoPagoTxResponseXml) unmarshaller.unmarshal(new StringReader(xml));
        } catch (Exception e) {
            log.error("Error al parsear XML de respuesta de GestoPago: {}", e.getMessage());
            throw new BusinessRuleException("Respuesta inválida recibida del proveedor de pagos");
        }
    }
}
