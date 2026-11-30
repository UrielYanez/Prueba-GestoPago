package com.proyecto.servicios.config;

import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Slf4j
@Configuration
public class FlywayConfig {

    @Value("${spring.flyway.locations:classpath:db/migration}")
    private String[] locations;

    @Value("${spring.flyway.table:flyway_schema_history}")
    private String historyTable;

    @Value("${spring.flyway.schemas:public}")
    private String schema;

    @Bean(name = "flyway")
    public Flyway flyway(@Qualifier("sfDatasource") DataSource dataSource) {
        log.info("Iniciando migraciones Flyway en schema '{}'", schema);
        try (var conn = dataSource.getConnection(); var stmt = conn.createStatement()) {
            stmt.execute("DO $$ BEGIN " +
                    "IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'transacciones_pago' AND column_name = 'referencia_telefono') THEN " +
                    "    ALTER TABLE transacciones_pago ALTER COLUMN referencia_telefono DROP NOT NULL; " +
                    "END IF; " +
                    "IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'transacciones_pago') THEN " +
                    "    ALTER TABLE transacciones_pago ADD COLUMN IF NOT EXISTS estado VARCHAR(30) NOT NULL DEFAULT 'EXITOSA'; " +
                    "    ALTER TABLE transacciones_pago ADD COLUMN IF NOT EXISTS hora_local VARCHAR(20); " +
                    "END IF; " +
                    "IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'clientes') THEN " +
                    "    ALTER TABLE clientes DROP CONSTRAINT IF EXISTS clientes_sexo_check; " +
                    "    UPDATE clientes SET sexo = 'MASCULINO' WHERE sexo = 'HOMBRE'; " +
                    "    UPDATE clientes SET sexo = 'FEMENINO' WHERE sexo = 'MUJER'; " +
                    "    ALTER TABLE clientes ADD CONSTRAINT clientes_sexo_check CHECK (sexo IN ('MASCULINO', 'FEMENINO', 'OTRO', 'PREFIERO_NO_DECIRLO')); " +
                    "END IF; " +
                    "CREATE TABLE IF NOT EXISTS depositos_cuenta (" +
                    "    id BIGSERIAL PRIMARY KEY, " +
                    "    folio VARCHAR(40) NOT NULL UNIQUE, " +
                    "    cuenta_id BIGINT NOT NULL REFERENCES cuentas(id), " +
                    "    numero_cuenta VARCHAR(20) NOT NULL, " +
                    "    monto NUMERIC(15, 2) NOT NULL, " +
                    "    saldo_anterior NUMERIC(15, 2) NOT NULL, " +
                    "    saldo_nuevo NUMERIC(15, 2) NOT NULL, " +
                    "    concepto VARCHAR(150), " +
                    "    realizado_por VARCHAR(100), " +
                    "    origen VARCHAR(30) NOT NULL DEFAULT 'DEPOSITO_DIRECTO', " +
                    "    fecha_deposito TIMESTAMP NOT NULL" +
                    "); " +
                    "CREATE TABLE IF NOT EXISTS carrito_items (" +
                    "    id BIGSERIAL PRIMARY KEY, " +
                    "    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE, " +
                    "    id_producto VARCHAR(50) NOT NULL, " +
                    "    cantidad INTEGER NOT NULL DEFAULT 1, " +
                    "    seleccionado BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "    monto_variable VARCHAR(30), " +
                    "    fecha_creacion TIMESTAMP NOT NULL, " +
                    "    fecha_actualizacion TIMESTAMP NOT NULL, " +
                    "    CONSTRAINT uk_carrito_usuario_producto UNIQUE (usuario_id, id_producto)" +
                    "); " +
                    "END $$;");
            log.info("Columnas de transacciones_pago verificadas y ajustadas exitosamente en PostgreSQL.");
        } catch (Exception e) {
            log.warn("Nota al verificar columnas de transacciones_pago: {}", e.getMessage());
        }

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations(locations)
                .table(historyTable)
                .schemas(schema)
                .baselineOnMigrate(true)
                .baselineVersion("4")
                .load();
        try {
            flyway.repair();
            flyway.migrate();
        } catch (Exception e) {
            log.warn("Flyway migrate warning: {}", e.getMessage());
        }
        return flyway;
    }
}
