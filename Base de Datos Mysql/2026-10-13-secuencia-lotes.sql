USE hrg_construmet_v3;

SET @hrg_necesita_secuencia_lote := (
  SELECT COUNT(*) = 0
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'lote_produccion'
    AND column_name = 'secuencia_lote'
);

SET @hrg_sql_secuencia_lote := IF(
  @hrg_necesita_secuencia_lote,
  'ALTER TABLE lote_produccion ADD COLUMN secuencia_lote INT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''Orden del lote dentro de su OP'' AFTER codigo_lote',
  'SELECT ''lote_produccion.secuencia_lote ya existe'' AS resultado'
);
PREPARE hrg_stmt FROM @hrg_sql_secuencia_lote;
EXECUTE hrg_stmt;
DEALLOCATE PREPARE hrg_stmt;

UPDATE lote_produccion l
JOIN (
  SELECT id_lote,
         ROW_NUMBER() OVER (PARTITION BY id_orden ORDER BY id_lote) AS posicion
  FROM lote_produccion
) orden_actual ON orden_actual.id_lote = l.id_lote
SET l.secuencia_lote = orden_actual.posicion
WHERE l.id_lote > 0
  AND l.secuencia_lote = 0;

SHOW COLUMNS FROM lote_produccion LIKE 'secuencia_lote';
