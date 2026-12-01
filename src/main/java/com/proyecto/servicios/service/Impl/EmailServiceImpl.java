package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import com.proyecto.servicios.entity.postgres.TransaccionPago;
import com.proyecto.servicios.exception.BusinessRuleException;
import com.proyecto.servicios.service.EmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailServiceImpl implements EmailService {

    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");

    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${spring.mail.username}")
    private String remitente;

    @Value("${spring.mail.webhook.url:}")
    private String webhookUrl;

    @Override
    public void enviarPinTransaccion(String destinatario, String nombreCliente, String pin, BigDecimal monto, String producto) {
        log.info("Preparando envío de PIN de confirmación para cliente: {} al correo: {}", nombreCliente, destinatario);
        String asunto = "Código de Seguridad para Confirmación de Pago - GestoPago";
        String cliente = escaparHtml(nombreCliente != null ? nombreCliente : "Cliente");
        String concepto = escaparHtml(producto != null ? producto : "Pago de servicio");
        String montoTexto = monto != null ? monto.toPlainString() : "0.00";

        String contenido = """
                <p style="margin:0 0 14px 0;font-size:15px;color:#2B2D31;">Hola <strong>{{cliente}}</strong>,</p>
                <p style="margin:0 0 18px 0;font-size:14px;color:#4B5563;line-height:1.6;">
                    Ingresa el siguiente código de seguridad de 6 dígitos para confirmar tu operación en GestoPago:
                </p>
                <div style="background:linear-gradient(180deg,#FFFDF5 0%,#FFF6D6 100%);border:2px dashed #FFC93C;border-radius:14px;padding:22px 16px;text-align:center;margin:20px 0;">
                    <span style="display:block;font-size:11px;font-weight:700;letter-spacing:1.4px;text-transform:uppercase;color:#8A6400;margin-bottom:8px;">Código de Autorización</span>
                    <span style="font-family:'Consolas','Courier New',monospace;font-size:36px;font-weight:800;letter-spacing:10px;color:#2B2D31;">{{pin}}</span>
                </div>
                <div style="background:linear-gradient(135deg,#F8F9FA 0%,#F1F2F4 100%);border-left:4px solid #FFC93C;border-radius:10px;padding:14px 16px;margin:18px 0;">
                    <p style="margin:4px 0;font-size:13px;color:#2B2D31;"><strong>Concepto:</strong> {{concepto}}</p>
                    <p style="margin:4px 0;font-size:13px;color:#2B2D31;"><strong>Monto total:</strong> ${{monto}} MXN</p>
                </div>
                <p style="margin:16px 0 0 0;font-size:12px;color:#B91C1C;line-height:1.5;">
                    Este código es personal, de un solo uso y expira en <strong>5 minutos</strong>. Si no realizaste esta solicitud, ignora este mensaje o cambia tu contraseña.
                </p>
                """
                .replace("{{cliente}}", cliente)
                .replace("{{pin}}", escaparHtml(pin))
                .replace("{{concepto}}", concepto)
                .replace("{{monto}}", montoTexto);

        String htmlContent = construirCorreoHtml(
                "AUTORIZACIÓN DE PAGO",
                "Confirmación de Operación",
                "Verificación de seguridad de un solo uso",
                contenido
        );

        enviarCorreo(destinatario, asunto, htmlContent, true);
    }

    @Override
    public void enviarComprobantePago(String destinatario, String nombreCliente, TransaccionPago tx) {
        String estado = tx.getEstado() != null ? tx.getEstado().name() : "EXITOSA";
        boolean esRechazada = "RECHAZADA".equals(estado);
        boolean esPendiente = "PENDIENTE_CONCILIACION".equals(estado);

        log.info("Enviando comprobante de pago ({}) a: {}", estado, destinatario);
        String asunto = esRechazada
                ? "Comprobante de Operación Rechazada (Saldo Reembolsado) - GestoPago"
                : esPendiente
                    ? "Comprobante Digital en Proceso - GestoPago"
                    : "Comprobante de Operación Aprobada - GestoPago";

        LocalDateTime fechaBase = tx.getFechaTransaccion() != null ? tx.getFechaTransaccion() : LocalDateTime.now(ZONA_MX);
        String fechaHora = fechaBase.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
        String pinGiftCard = tx.getPinGiftCard();
        String autorizacion = (tx.getNumAutorizacion() != null && !tx.getNumAutorizacion().isBlank() && !"-1".equals(tx.getNumAutorizacion()))
                ? tx.getNumAutorizacion()
                : "No asignado";
        String idTxProv = (tx.getIdTxProveedor() != null && !tx.getIdTxProveedor().isBlank()) ? tx.getIdTxProveedor() : "—";
        String nombreProd = (tx.getNombreProducto() != null && !tx.getNombreProducto().isBlank())
                ? tx.getNombreProducto()
                : "Producto #" + tx.getIdProducto();
        String nombreServ = (tx.getNombreServicio() != null && !tx.getNombreServicio().isBlank())
                ? tx.getNombreServicio()
                : "Servicio GestoPago";
        String tipoOperacion = Boolean.TRUE.equals(tx.getBandera())
                ? "Recarga telefónica"
                : "Pago de servicio / Gift Card";

        String upc = escaparHtml(tx.getUpc() != null ? tx.getUpc() : "PENDIENTE");
        BigDecimal monto = tx.getMonto() != null ? tx.getMonto() : BigDecimal.ZERO;
        String montoFmt = String.format(java.util.Locale.US, "%,.2f", monto);

        String numeroCuenta = "—";
        String saldoPosteriorFmt = "—";
        String titularCompleto = nombreCliente != null ? nombreCliente : "Titular GestoPago";
        String correoTitular = destinatario != null ? destinatario : "—";
        try {
            if (tx.getCuenta() != null) {
                if (tx.getCuenta().getNumeroCuenta() != null) {
                    numeroCuenta = tx.getCuenta().getNumeroCuenta();
                }
                if (tx.getCuenta().getSaldo() != null) {
                    saldoPosteriorFmt = "$" + String.format(java.util.Locale.US, "%,.2f", tx.getCuenta().getSaldo()) + " MXN";
                }
                if (tx.getCuenta().getCliente() != null) {
                    var cl = tx.getCuenta().getCliente();
                    String nc = ((cl.getNombre() != null ? cl.getNombre() : "") + " "
                            + (cl.getApellidoPaterno() != null ? cl.getApellidoPaterno() : "")).trim();
                    if (!nc.isBlank()) {
                        titularCompleto = nc;
                    }
                    if (cl.getCorreoElectronico() != null && !cl.getCorreoElectronico().isBlank()) {
                        correoTitular = cl.getCorreoElectronico();
                    }
                }
            }
        } catch (Exception ignored) {
        }

        String codigoSanitizado = sanitizarCodigoCorreo(tx.getCodigoRespuesta(), estado);
        String mensajeSanitizado = sanitizarMensajeCorreo(tx.getMensajeRespuesta(), tx.getCodigoRespuesta(), estado);

        String badgeBg = esRechazada ? "#FEF2F2" : esPendiente ? "#FFFBEB" : "#ECFDF5";
        String badgeBorder = esRechazada ? "#FCA5A5" : esPendiente ? "#FCD34D" : "#6EE7B7";
        String badgeColor = esRechazada ? "#B91C1C" : esPendiente ? "#B45309" : "#047857";
        String badgeLabel = esRechazada ? "RECHAZADA (REEMBOLSADA)" : esPendiente ? "PENDIENTE DE CONCILIACIÓN" : "APROBADA";

        String pinBoxHtml = "";
        if (pinGiftCard != null && !pinGiftCard.isBlank()) {
            pinBoxHtml = """
                <div style="background:linear-gradient(180deg,#FFFDF5 0%,#FFF3C4 100%);border:2px dashed #FFC93C;padding:16px;border-radius:12px;text-align:center;margin:18px 0;">
                    <p style="margin:0;font-size:11px;color:#8A6400;font-weight:700;text-transform:uppercase;letter-spacing:1.2px;">Código / PIN de Activación (Gift Card)</p>
                    <p style="margin:8px 0 0 0;font-family:'Consolas','Courier New',monospace;font-size:22px;font-weight:800;color:#2B2D31;letter-spacing:3px;">{{pinGiftCard}}</p>
                </div>
                """.replace("{{pinGiftCard}}", escaparHtml(pinGiftCard));
        }

        String rechazoBoxHtml = "";
        if (esRechazada) {
            rechazoBoxHtml = """
                <div style="background:#FEF2F2;border:1px solid #FCA5A5;border-radius:12px;padding:15px 16px;margin:18px 0;">
                    <p style="margin:0 0 6px 0;font-size:13px;font-weight:700;color:#B91C1C;">Motivo del rechazo y confirmación de reembolso</p>
                    <p style="margin:0 0 8px 0;font-size:13px;color:#7F1D1D;line-height:1.5;">{{motivoRechazo}}</p>
                    <p style="margin:0;font-size:12px;font-weight:700;color:#047857;">Importe reintegrado automáticamente a tu cuenta origen: ${{montoFmt}} MXN</p>
                </div>
                """
                    .replace("{{motivoRechazo}}", escaparHtml(mensajeSanitizado))
                    .replace("{{montoFmt}}", montoFmt);
        }

        String filasDestinoHtml = "";
        if (tx.getTelefono() != null && !tx.getTelefono().isBlank()) {
            filasDestinoHtml += """
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Teléfono destino</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{telefono}}</td>
                    </tr>
                    """.replace("{{telefono}}", escaparHtml(tx.getTelefono()));
        }
        if (tx.getReferencia() != null && !tx.getReferencia().isBlank()) {
            filasDestinoHtml += """
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Referencia / Recibo</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{referencia}}</td>
                    </tr>
                    """.replace("{{referencia}}", escaparHtml(tx.getReferencia()));
        }

        String filaIdOpCliente = "";
        if (tx.getIdOperacionCliente() != null && !tx.getIdOperacionCliente().isBlank()) {
            filaIdOpCliente = """
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">ID Operación Cliente</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:11px;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{idOpCliente}}</td>
                    </tr>
                    """.replace("{{idOpCliente}}", escaparHtml(tx.getIdOperacionCliente()));
        }

        String introTexto = esRechazada
                ? "Tu operación fue rechazada por el proveedor, pero tu saldo retenido fue reembolsado automáticamente a tu cuenta."
                : esPendiente
                    ? "Tu operación quedó registrada en validación con el proveedor. Puedes consultar el resultado o conciliarla desde tu historial."
                    : "Tu operación fue procesada y confirmada correctamente. Aquí tienes tu comprobante digital completo:";

        String tituloCabecera = esRechazada
                ? "Operación Rechazada y Reembolsada"
                : esPendiente
                    ? "Operación Pendiente de Conciliación"
                    : "Pago Realizado con Éxito";

        String leyendaBoxHtml = "";
        if (tx.getLeyendaProducto() != null && !tx.getLeyendaProducto().isBlank()) {
            leyendaBoxHtml = """
                <div style="background:#FFFDF5;border:1px solid #FCD34D;border-left:4px solid #FFC93C;border-radius:10px;padding:13px 15px;margin:16px 0;">
                    <p style="margin:0 0 5px 0;font-size:11px;font-weight:700;color:#8A6400;text-transform:uppercase;letter-spacing:0.8px;">Leyenda e instrucciones del producto</p>
                    <p style="margin:0;font-size:12.5px;color:#2B2D31;line-height:1.55;white-space:pre-line;">{{leyendaProducto}}</p>
                </div>
                """.replace("{{leyendaProducto}}", escaparHtml(tx.getLeyendaProducto().trim()));
        }

        String contenido = """
                <p style="margin:0 0 10px 0;font-size:15px;color:#2B2D31;">Hola <strong>{{nombreCliente}}</strong>,</p>
                <p style="margin:0 0 16px 0;font-size:13.5px;color:#4B5563;line-height:1.6;">
                    {{introTexto}}
                </p>

                <div style="background:#F8F9FA;border:1px solid #D9DADC;border-radius:12px;padding:16px;margin:14px 0;">
                    <table style="width:100%;border-collapse:collapse;">
                        <tr>
                            <td style="vertical-align:top;">
                                <p style="margin:0;font-size:11px;font-weight:700;color:#6B7280;text-transform:uppercase;letter-spacing:0.8px;">{{nombreServ}}</p>
                                <p style="margin:4px 0 4px 0;font-size:16px;font-weight:800;color:#2B2D31;">{{nombreProd}}</p>
                                <p style="margin:0;font-size:12px;color:#6B7280;">{{tipoOperacion}}</p>
                            </td>
                            <td style="vertical-align:top;text-align:right;">
                                <p style="margin:0;font-size:20px;font-weight:800;color:#2B2D31;">${{montoFmt}} MXN</p>
                                <span style="display:inline-block;margin-top:6px;padding:4px 10px;border-radius:999px;font-size:10.5px;font-weight:800;background:{{badgeBg}};border:1px solid {{badgeBorder}};color:{{badgeColor}};">{{badgeLabel}}</span>
                            </td>
                        </tr>
                    </table>
                </div>

                {{pinBoxHtml}}
                {{rechazoBoxHtml}}

                <table style="width:100%;border-collapse:collapse;margin:16px 0;border:1px solid #D9DADC;border-radius:10px;overflow:hidden;">
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;width:44%;">Titular de la cuenta</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#2B2D31;text-align:right;">{{titularCompleto}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Correo del titular</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{correoTitular}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Cuenta origen</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{numeroCuenta}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Saldo posterior en cuenta</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;">{{saldoPosterior}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Servicio / Compañía</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{nombreServ}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Producto</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#2B2D31;text-align:right;">{{nombreProd}}</td>
                    </tr>
                    {{filasDestinoHtml}}
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Número de autorización</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{autorizacion}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">ID Transacción Proveedor</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{idTxProv}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Código único (UPC)</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-family:'Consolas','Courier New',monospace;font-size:11.5px;color:#2B2D31;text-align:right;">{{upc}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Código de respuesta</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;">{{codigoSanitizado}}</td>
                    </tr>
                    {{filaIdOpCliente}}
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Registro interno</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{registroInterno}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Fecha y hora</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{fechaHora}}</td>
                    </tr>
                    <tr style="background:linear-gradient(90deg,#2B2D31 0%,#3A3D44 100%);">
                        <td style="padding:12px 14px;font-size:13.5px;font-weight:700;color:#D9DADC;">Importe de la operación</td>
                        <td style="padding:12px 14px;font-size:16px;font-weight:800;color:#FFC93C;text-align:right;">${{montoFmt}} MXN</td>
                    </tr>
                </table>

                {{leyendaBoxHtml}}

                <div style="background:linear-gradient(135deg,#F8F9FA 0%,#F1F2F4 100%);border-left:4px solid #FFC93C;border-radius:10px;padding:13px 15px;margin:16px 0 0 0;">
                    <p style="margin:0;font-size:12.5px;color:#2B2D31;line-height:1.55;">
                        <strong>Descarga tu comprobante en PDF:</strong> Puedes consultar y descargar este recibo en formato PDF en cualquier momento desde el apartado de <strong>Historial</strong> en la aplicación web o móvil de GestoPago.
                    </p>
                </div>
                """
                .replace("{{nombreCliente}}", escaparHtml(nombreCliente != null ? nombreCliente : "Cliente"))
                .replace("{{introTexto}}", escaparHtml(introTexto))
                .replace("{{nombreServ}}", escaparHtml(nombreServ))
                .replace("{{nombreProd}}", escaparHtml(nombreProd))
                .replace("{{tipoOperacion}}", escaparHtml(tipoOperacion))
                .replace("{{montoFmt}}", montoFmt)
                .replace("{{badgeBg}}", badgeBg)
                .replace("{{badgeBorder}}", badgeBorder)
                .replace("{{badgeColor}}", badgeColor)
                .replace("{{badgeLabel}}", badgeLabel)
                .replace("{{pinBoxHtml}}", pinBoxHtml)
                .replace("{{rechazoBoxHtml}}", rechazoBoxHtml)
                .replace("{{titularCompleto}}", escaparHtml(titularCompleto))
                .replace("{{correoTitular}}", escaparHtml(correoTitular))
                .replace("{{numeroCuenta}}", escaparHtml(numeroCuenta))
                .replace("{{saldoPosterior}}", escaparHtml(saldoPosteriorFmt))
                .replace("{{filasDestinoHtml}}", filasDestinoHtml)
                .replace("{{autorizacion}}", escaparHtml(autorizacion))
                .replace("{{idTxProv}}", escaparHtml(idTxProv))
                .replace("{{upc}}", upc)
                .replace("{{codigoSanitizado}}", escaparHtml(codigoSanitizado))
                .replace("{{filaIdOpCliente}}", filaIdOpCliente)
                .replace("{{registroInterno}}", tx.getId() != null ? "#" + tx.getId() : "—")
                .replace("{{fechaHora}}", fechaHora)
                .replace("{{leyendaBoxHtml}}", leyendaBoxHtml);

        String htmlContent = construirCorreoHtml(
                "COMPROBANTE DIGITAL",
                tituloCabecera,
                "Folio UPC: " + (tx.getUpc() != null ? tx.getUpc() : "PENDIENTE"),
                contenido
        );

        enviarCorreo(destinatario, asunto, htmlContent, false);
    }

    private String sanitizarCodigoCorreo(String codigo, String estado) {
        if ("01".equals(codigo)) {
            return "APROBADO";
        }
        if ("06".equals(codigo)) {
            return "CONCILIADO_APROBADO";
        }
        if ("RECHAZADA".equals(estado) || "70".equals(codigo) || "55".equals(codigo)
                || "-1".equals(codigo) || "ERR_COM".equals(codigo) || "ERR_XML".equals(codigo)) {
            return "RECHAZADO";
        }
        return (codigo != null && !codigo.isBlank()) ? codigo : "EXITOSA".equals(estado) ? "APROBADO" : estado;
    }

    private String sanitizarMensajeCorreo(String mensaje, String codigo, String estado) {
        if ("01".equals(codigo) || "06".equals(codigo) || "EXITOSA".equals(estado)) {
            return "Operación realizada con éxito.";
        }
        if ("55".equals(codigo) || (mensaje != null && (mensaje.contains("validIPS")
                || mensaje.contains("lista blanca") || mensaje.contains("IP=")))) {
            return "El servicio no está disponible temporalmente.";
        }
        if ("70".equals(codigo)) {
            return "El proveedor no pudo aplicar la operación.";
        }
        if ("ERR_COM".equals(codigo) || "ERR_XML".equals(codigo)) {
            return "No fue posible conectar con el proveedor del servicio.";
        }
        if (mensaje == null || mensaje.isBlank() || mensaje.contains("{")) {
            return "La operación fue declinada por el proveedor.";
        }
        return mensaje.length() > 180 ? mensaje.substring(0, 177) + "..." : mensaje;
    }

    @Override
    public void enviarComprobanteDeposito(String destinatario, String nombreCliente, DepositoCuenta deposito) {
        log.info("Enviando comprobante de depósito {} a: {}", deposito.getFolio(), destinatario);
        String asunto = "Comprobante de Depósito Aplicado - GestoPago";

        LocalDateTime fechaBase = deposito.getFechaDeposito() != null
                ? deposito.getFechaDeposito()
                : LocalDateTime.now(ZONA_MX);
        String fechaHora = fechaBase.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));

        String folio = escaparHtml(deposito.getFolio() != null ? deposito.getFolio() : "N/A");
        String numeroCuenta = escaparHtml(deposito.getNumeroCuenta() != null ? deposito.getNumeroCuenta() : "—");
        String concepto = escaparHtml((deposito.getConcepto() != null && !deposito.getConcepto().isBlank())
                ? deposito.getConcepto()
                : "Depósito de saldo");
        String origenLabel = "DEPOSITO_ADMIN".equalsIgnoreCase(deposito.getOrigen())
                ? "Abono administrativo"
                : "Depósito directo";
        String realizadoPor = escaparHtml((deposito.getRealizadoPor() != null && !deposito.getRealizadoPor().isBlank())
                ? deposito.getRealizadoPor()
                : (destinatario != null ? destinatario : "—"));

        BigDecimal monto = deposito.getMonto() != null ? deposito.getMonto() : BigDecimal.ZERO;
        BigDecimal saldoAnterior = deposito.getSaldoAnterior() != null ? deposito.getSaldoAnterior() : BigDecimal.ZERO;
        BigDecimal saldoNuevo = deposito.getSaldoNuevo() != null ? deposito.getSaldoNuevo() : BigDecimal.ZERO;
        String montoFmt = String.format(java.util.Locale.US, "%,.2f", monto);
        String saldoAntFmt = String.format(java.util.Locale.US, "%,.2f", saldoAnterior);
        String saldoNuevoFmt = String.format(java.util.Locale.US, "%,.2f", saldoNuevo);

        String titularCompleto = (nombreCliente != null && !nombreCliente.isBlank()) ? nombreCliente : "Titular GestoPago";
        String correoTitular = (destinatario != null && !destinatario.isBlank()) ? destinatario : "—";

        String contenido = """
                <p style="margin:0 0 10px 0;font-size:15px;color:#2B2D31;">Hola <strong>{{nombreCliente}}</strong>,</p>
                <p style="margin:0 0 16px 0;font-size:13.5px;color:#4B5563;line-height:1.6;">
                    El depósito de saldo a tu cuenta fue aplicado correctamente. Aquí tienes tu comprobante digital completo:
                </p>

                <div style="background:#F8F9FA;border:1px solid #D9DADC;border-radius:12px;padding:16px;margin:14px 0;">
                    <table style="width:100%;border-collapse:collapse;">
                        <tr>
                            <td style="vertical-align:top;">
                                <p style="margin:0;font-size:11px;font-weight:700;color:#6B7280;text-transform:uppercase;letter-spacing:0.8px;">ABONO A CUENTA</p>
                                <p style="margin:4px 0 4px 0;font-size:16px;font-weight:800;color:#2B2D31;">Cuenta {{numeroCuenta}}</p>
                                <p style="margin:0;font-size:12px;color:#6B7280;">{{concepto}}</p>
                            </td>
                            <td style="vertical-align:top;text-align:right;">
                                <p style="margin:0;font-size:20px;font-weight:800;color:#047857;">+${{montoFmt}} MXN</p>
                                <span style="display:inline-block;margin-top:6px;padding:4px 10px;border-radius:999px;font-size:10.5px;font-weight:800;background:#ECFDF5;border:1px solid #6EE7B7;color:#047857;">APLICADO</span>
                            </td>
                        </tr>
                    </table>
                </div>

                <table style="width:100%;border-collapse:collapse;margin:16px 0;border:1px solid #D9DADC;border-radius:10px;overflow:hidden;">
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;width:44%;">Folio de depósito</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{folio}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Titular de la cuenta</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#2B2D31;text-align:right;">{{titularCompleto}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Correo del titular</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{correoTitular}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Cuenta abonada</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;font-family:'Consolas','Courier New',monospace;">{{numeroCuenta}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Saldo anterior</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">${{saldoAntFmt}} MXN</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Monto depositado</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#047857;text-align:right;">+${{montoFmt}} MXN</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Saldo nuevo</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:700;color:#2B2D31;text-align:right;">${{saldoNuevoFmt}} MXN</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Concepto</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{concepto}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Origen del movimiento</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{origenLabel}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Realizado por</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{realizadoPor}}</td>
                    </tr>
                    <tr>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;font-weight:600;color:#5C6068;">Fecha y hora</td>
                        <td style="padding:9px 14px;border-bottom:1px solid #E5E7EB;font-size:12px;color:#2B2D31;text-align:right;">{{fechaHora}}</td>
                    </tr>
                    <tr style="background:linear-gradient(90deg,#2B2D31 0%,#3A3D44 100%);">
                        <td style="padding:12px 14px;font-size:13.5px;font-weight:700;color:#D9DADC;">Total Abonado</td>
                        <td style="padding:12px 14px;font-size:16px;font-weight:800;color:#FFC93C;text-align:right;">+${{montoFmt}} MXN</td>
                    </tr>
                </table>

                <div style="background:linear-gradient(135deg,#F8F9FA 0%,#F1F2F4 100%);border-left:4px solid #FFC93C;border-radius:10px;padding:13px 15px;margin:16px 0 0 0;">
                    <p style="margin:0;font-size:12.5px;color:#2B2D31;line-height:1.55;">
                        <strong>Descarga tu comprobante en PDF:</strong> Puedes consultar y descargar este recibo en formato PDF en cualquier momento desde el apartado de <strong>Historial de depósitos</strong> en la aplicación web o móvil de GestoPago.
                    </p>
                </div>
                """
                .replace("{{nombreCliente}}", escaparHtml(titularCompleto))
                .replace("{{titularCompleto}}", escaparHtml(titularCompleto))
                .replace("{{correoTitular}}", escaparHtml(correoTitular))
                .replace("{{numeroCuenta}}", numeroCuenta)
                .replace("{{concepto}}", concepto)
                .replace("{{montoFmt}}", montoFmt)
                .replace("{{saldoAntFmt}}", saldoAntFmt)
                .replace("{{saldoNuevoFmt}}", saldoNuevoFmt)
                .replace("{{folio}}", folio)
                .replace("{{origenLabel}}", escaparHtml(origenLabel))
                .replace("{{realizadoPor}}", realizadoPor)
                .replace("{{fechaHora}}", fechaHora);

        String htmlContent = construirCorreoHtml(
                "COMPROBANTE DIGITAL",
                "Depósito Aplicado con Éxito",
                "Folio: " + (deposito.getFolio() != null ? deposito.getFolio() : "N/A"),
                contenido
        );

        enviarCorreo(destinatario, asunto, htmlContent, false);
    }

    @Override
    public void enviarCodigoRecuperacionPassword(String destinatario, String nombreCliente, String codigo) {
        log.info("Enviando código OTP de recuperación de contraseña a: {}", destinatario);
        String asunto = "Recuperación de Contraseña - GestoPago";
        String contenido = """
                <p style="margin:0 0 14px 0;font-size:15px;color:#2B2D31;">Hola <strong>{{nombreCliente}}</strong>,</p>
                <p style="margin:0 0 18px 0;font-size:14px;color:#4B5563;line-height:1.6;">
                    Recibimos una solicitud para restablecer tu contraseña en GestoPago. Ingresa el siguiente código en la aplicación:
                </p>
                <div style="background:linear-gradient(180deg,#FFFDF5 0%,#FFF6D6 100%);border:2px dashed #FFC93C;border-radius:14px;padding:22px 16px;text-align:center;margin:20px 0;">
                    <span style="display:block;font-size:11px;font-weight:700;letter-spacing:1.4px;text-transform:uppercase;color:#8A6400;margin-bottom:8px;">Código de Recuperación</span>
                    <span style="font-family:'Consolas','Courier New',monospace;font-size:34px;font-weight:800;letter-spacing:10px;color:#2B2D31;">{{codigo}}</span>
                </div>
                <p style="margin:16px 0 0 0;font-size:12px;color:#B91C1C;line-height:1.5;">
                    Este código es de un solo uso y expira en <strong>10 minutos</strong>. Si no realizaste esta solicitud, puedes ignorar este correo.
                </p>
                """
                .replace("{{nombreCliente}}", escaparHtml(nombreCliente != null ? nombreCliente : "Usuario"))
                .replace("{{codigo}}", escaparHtml(codigo));

        String htmlContent = construirCorreoHtml(
                "SEGURIDAD DE CUENTA",
                "Restablecimiento de Contraseña",
                "Verificación para cambio de clave de acceso",
                contenido
        );
        enviarCorreo(destinatario, asunto, htmlContent, true);
    }

    @Override
    public void enviarConfirmacionCambioPassword(String destinatario, String nombreCliente) {
        log.info("Enviando confirmación de cambio de contraseña a: {}", destinatario);
        String asunto = "Contraseña Actualizada - GestoPago";
        String contenido = """
                <p style="margin:0 0 14px 0;font-size:15px;color:#2B2D31;">Hola <strong>{{nombreCliente}}</strong>,</p>
                <div style="background:linear-gradient(135deg,#F8F9FA 0%,#F1F2F4 100%);border-left:4px solid #FFC93C;border-radius:10px;padding:16px;margin:16px 0;">
                    <p style="margin:0;font-size:14px;color:#2B2D31;line-height:1.6;">
                        Tu contraseña de GestoPago fue actualizada correctamente. Por protección, cerramos todas tus sesiones activas anteriores.
                    </p>
                </div>
                <p style="margin:14px 0 0 0;font-size:13px;color:#5C6068;line-height:1.5;">
                    Si no reconoces este movimiento, comunícate de inmediato con un administrador.
                </p>
                """.replace("{{nombreCliente}}", escaparHtml(nombreCliente != null ? nombreCliente : "Usuario"));

        String htmlContent = construirCorreoHtml(
                "AVISO DE SEGURIDAD",
                "Contraseña Actualizada",
                "Confirmación de cambio en tu cuenta",
                contenido
        );
        enviarCorreo(destinatario, asunto, htmlContent, false);
    }

    private String construirCorreoHtml(String etiqueta, String titulo, String subtitulo, String contenidoHtml) {
        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                </head>
                <body style="margin:0;padding:24px 12px;background-color:#ECEDEF;font-family:'Segoe UI',Inter,Arial,sans-serif;">
                    <div style="max-width:580px;margin:0 auto;background:#FFFFFF;border:1px solid #D9DADC;border-radius:16px;overflow:hidden;box-shadow:0 12px 30px rgba(43,45,49,0.12);">
                        <div style="height:5px;background:linear-gradient(90deg,#FFC93C 0%,#F5B014 55%,#FFD666 100%);"></div>
                        <div style="background:linear-gradient(135deg,#1E2023 0%,#2B2D31 55%,#3C4049 100%);padding:28px 24px;text-align:center;">
                            <div style="display:inline-block;width:44px;height:44px;line-height:44px;border-radius:12px;background:linear-gradient(135deg,#FFC93C 0%,#F5B014 100%);color:#2B2D31;font-weight:900;font-size:17px;letter-spacing:0.5px;margin-bottom:12px;">GP</div>
                            <div style="margin-bottom:8px;">
                                <span style="display:inline-block;padding:4px 10px;border-radius:999px;background:rgba(255,201,60,0.18);color:#FFC93C;font-size:10px;font-weight:700;letter-spacing:1.2px;text-transform:uppercase;">{{etiqueta}}</span>
                            </div>
                            <h1 style="margin:0;font-size:22px;font-weight:700;color:#FFFFFF;line-height:1.3;">{{titulo}}</h1>
                            <p style="margin:6px 0 0 0;font-size:13px;color:#D9DADC;">{{subtitulo}}</p>
                        </div>
                        <div style="padding:28px 26px;">
                            {{contenidoHtml}}
                        </div>
                        <div style="background:linear-gradient(180deg,#F8F9FA 0%,#F1F2F4 100%);padding:16px 20px;text-align:center;border-top:1px solid #D9DADC;">
                            <p style="margin:0;font-size:12px;font-weight:600;color:#2B2D31;">GestoPago · Plataforma Financiera y Pagos de Servicios</p>
                            <p style="margin:4px 0 0 0;font-size:11px;color:#5C6068;">© {{anio}} GestoPago. Mensaje automático de seguridad.</p>
                        </div>
                    </div>
                </body>
                </html>
                """
                .replace("{{etiqueta}}", escaparHtml(etiqueta))
                .replace("{{titulo}}", escaparHtml(titulo))
                .replace("{{subtitulo}}", escaparHtml(subtitulo))
                .replace("{{contenidoHtml}}", contenidoHtml)
                .replace("{{anio}}", String.valueOf(Year.now(ZONA_MX).getValue()));
    }

    private String escaparHtml(String texto) {
        if (texto == null) {
            return "";
        }
        return texto
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private void enviarCorreo(String destinatario, String asunto, String htmlContent, boolean lanzarExcepcionSiFalla) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(remitente);
            helper.setTo(destinatario);
            helper.setSubject(asunto);
            helper.setText(htmlContent, true);
            mailSender.send(message);
            log.info("Correo enviado exitosamente vía SMTP a: {}", destinatario);
            return;
        } catch (MessagingException | org.springframework.mail.MailException e) {
            log.warn("Fallo envío SMTP a {} ({}). Verificando respaldo Webhook...", destinatario, e.getMessage());
            if (webhookUrl != null && !webhookUrl.isBlank() && enviarPorWebhook(destinatario, asunto, htmlContent)) {
                return;
            }
            if (lanzarExcepcionSiFalla) {
                log.error("Error al enviar correo a {}: {}", destinatario, e.getMessage(), e);
                throw new BusinessRuleException("No se pudo enviar el correo: " + e.getMessage());
            }
            log.error("No fue posible enviar el comprobante por correo (ni SMTP ni Webhook) a {}: {}", destinatario, e.getMessage(), e);
        }
    }

    private boolean enviarPorWebhook(String destinatario, String asunto, String htmlContent) {
        try {
            String jsonBody = objectMapper.writeValueAsString(Map.of(
                    "to", destinatario,
                    "subject", asunto,
                    "htmlBody", htmlContent
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl.trim()))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            String cuerpo = response.body() != null ? response.body() : "";
            String cuerpoLower = cuerpo.trim().toLowerCase(java.util.Locale.ROOT);
            if (response.uri() != null && response.uri().toString().contains("accounts.google.com")) {
                log.warn("El Webhook HTTPS redirigió a autenticación de Google.");
                return false;
            }
            if (cuerpoLower.startsWith("<!doctype") || cuerpoLower.startsWith("<html")
                    || cuerpoLower.contains("\"error\"") || cuerpoLower.contains("exception")
                    || cuerpoLower.contains("\"ok\":false") || cuerpoLower.contains("\"success\":false")) {
                String snippet = cuerpo.length() > 160 ? cuerpo.substring(0, 160) : cuerpo;
                log.warn("El Webhook HTTPS devolvió una respuesta no válida (HTTP {}): {}", response.statusCode(), snippet);
                return false;
            }
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Correo enviado exitosamente vía Webhook HTTPS a: {}", destinatario);
                return true;
            }
            log.warn("El Webhook HTTPS respondió HTTP {} al enviar a {}.", response.statusCode(), destinatario);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Envío vía Webhook HTTPS interrumpido para {}: {}", destinatario, e.getMessage());
        } catch (Exception e) {
            log.warn("Fallo al enviar vía Webhook HTTPS a {}: {}", destinatario, e.getMessage());
        }
        return false;
    }

    private String obtenerDetalleReferencia(TransaccionPago tx) {
        if (Boolean.TRUE.equals(tx.getBandera())) {
            return "Teléfono: " + tx.getTelefono();
        }
        if (tx.getReferencia() != null && !tx.getReferencia().isBlank()) {
            return "Referencia: " + tx.getReferencia();
        }
        return "Tarjeta de Regalo / PIN Digital";
    }
}
