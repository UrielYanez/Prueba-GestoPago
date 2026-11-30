ALTER TABLE clientes DROP CONSTRAINT IF EXISTS clientes_sexo_check;
UPDATE clientes SET sexo = 'MASCULINO' WHERE sexo = 'HOMBRE';
UPDATE clientes SET sexo = 'FEMENINO' WHERE sexo = 'MUJER';
ALTER TABLE clientes ADD CONSTRAINT clientes_sexo_check
    CHECK (sexo IN ('MASCULINO', 'FEMENINO', 'OTRO', 'PREFIERO_NO_DECIRLO'));
