-- Relación directa lote -> producto pedida para el flujo PMP/OP.
-- Compatible con SQL_SAFE_UPDATES; no elimina el vínculo histórico con id_op_modelo.
-- Ejecutar en hrgconstrumet antes de iniciar el backend actualizado.

SET @db := DATABASE();

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema=@db AND table_name='lote_produccion' AND column_name='id_producto')=0,
  'ALTER TABLE lote_produccion ADD COLUMN id_producto BIGINT UNSIGNED NULL AFTER id_op',
  'SELECT ''lote_produccion.id_producto ya existe'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.statistics
   WHERE table_schema=@db AND table_name='lote_produccion' AND index_name='ix_lote_producto')=0,
  'ALTER TABLE lote_produccion ADD KEY ix_lote_producto (id_producto)',
  'SELECT ''ix_lote_producto ya existe'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

UPDATE lote_produccion l
JOIN orden_produccion o ON o.id_op=l.id_op
SET l.id_producto=o.id_producto
WHERE l.id_producto IS NULL AND l.id_lote>0;

-- Debe devolver cero antes de continuar.
SELECT COUNT(*) AS lotes_sin_producto
FROM lote_produccion
WHERE id_producto IS NULL AND id_lote>0;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema=@db AND table_name='lote_produccion'
     AND column_name='id_producto' AND is_nullable='YES')=1,
  'ALTER TABLE lote_produccion MODIFY COLUMN id_producto BIGINT UNSIGNED NOT NULL',
  'SELECT ''lote_produccion.id_producto ya es NOT NULL'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.key_column_usage
   WHERE constraint_schema=@db AND table_name='lote_produccion'
     AND constraint_name='fk_lote_producto')=0,
  'ALTER TABLE lote_produccion ADD CONSTRAINT fk_lote_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT',
  'SELECT ''fk_lote_producto ya existe'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

SELECT l.id_lote,l.codigo_lote,l.id_op,l.id_producto,p.sku,p.nombre
FROM lote_produccion l JOIN producto p ON p.id_producto=l.id_producto
ORDER BY l.id_op,l.secuencia,l.id_lote;
