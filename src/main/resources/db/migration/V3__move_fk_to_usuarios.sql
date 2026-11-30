DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'usuarios'
          AND column_name = 'cliente_id'
    ) THEN
        ALTER TABLE usuarios ADD COLUMN cliente_id BIGINT;
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_usuarios_cliente'
    ) THEN
        ALTER TABLE usuarios
            ADD CONSTRAINT fk_usuarios_cliente FOREIGN KEY (cliente_id) REFERENCES clientes(id);
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'clientes'
          AND column_name = 'usuario_id'
    ) THEN
        EXECUTE '
            UPDATE usuarios u
            SET cliente_id = c.id
            FROM clientes c
            WHERE c.usuario_id = u.id
              AND u.cliente_id IS NULL
        ';
        ALTER TABLE clientes DROP COLUMN usuario_id;
    END IF;
END $$;
