CREATE TABLE IF NOT EXISTS depositos_cuenta (
    id BIGSERIAL PRIMARY KEY,
    folio VARCHAR(40) NOT NULL UNIQUE,
    cuenta_id BIGINT NOT NULL REFERENCES cuentas(id),
    numero_cuenta VARCHAR(20) NOT NULL,
    monto NUMERIC(15, 2) NOT NULL,
    saldo_anterior NUMERIC(15, 2) NOT NULL,
    saldo_nuevo NUMERIC(15, 2) NOT NULL,
    concepto VARCHAR(150),
    realizado_por VARCHAR(100),
    origen VARCHAR(30) NOT NULL DEFAULT 'DEPOSITO_DIRECTO',
    fecha_deposito TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_depositos_cuenta_id ON depositos_cuenta(cuenta_id);
CREATE INDEX IF NOT EXISTS idx_depositos_numero_cuenta ON depositos_cuenta(numero_cuenta);
CREATE INDEX IF NOT EXISTS idx_depositos_fecha ON depositos_cuenta(fecha_deposito DESC);
