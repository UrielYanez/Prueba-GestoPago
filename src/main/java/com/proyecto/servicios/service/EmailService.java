package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import com.proyecto.servicios.entity.postgres.TransaccionPago;
import java.math.BigDecimal;

public interface EmailService {

    /**
     * Envía el código de confirmación (PIN / OTP) al correo del cliente.
     *
     * @param destinatario Correo electrónico del cliente.
     * @param nombreCliente Nombre o razón social del cliente.
     * @param pin Código OTP de 6 dígitos.
     * @param monto Monto de la transacción a confirmar.
     * @param producto Nombre o identificador del producto a pagar.
     */
    void enviarPinTransaccion(String destinatario, String nombreCliente, String pin, BigDecimal monto, String producto);

    /**
     * Envía el comprobante / ticket de pago (exitoso, rechazado o pendiente) al cliente.
     */
    void enviarComprobantePago(String destinatario, String nombreCliente, TransaccionPago transaccion);

    /**
     * Envía el comprobante de depósito / ingreso de saldo a una cuenta.
     */
    void enviarComprobanteDeposito(String destinatario, String nombreCliente, DepositoCuenta deposito);

    void enviarCodigoRecuperacionPassword(String destinatario, String nombreCliente, String codigo);

    void enviarConfirmacionCambioPassword(String destinatario, String nombreCliente);
}
