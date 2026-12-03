-- Ejecutar una sola vez si la tabla compras ya existe en la base de datos.
ALTER TABLE compras
  ADD COLUMN clave_idempotencia VARCHAR(80) NULL AFTER numero_documento,
  ADD UNIQUE KEY ux_compras_idempotencia (clave_idempotencia);
