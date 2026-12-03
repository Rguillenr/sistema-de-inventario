-- Corrige el esquema del Plan Maestro para el backend actual.
-- Ejecutable sobre hrg_construmet_v3; omite columnas que ya existan.
USE hrg_construmet_v3;

SET @ddl_op_seq = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='orden_produccion' AND column_name='secuencia_plan') = 0,
  'ALTER TABLE orden_produccion ADD COLUMN secuencia_plan INT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''Orden de la OP dentro del plan maestro''',
  'SELECT ''orden_produccion.secuencia_plan ya existe'''
);
PREPARE stmt_op_seq FROM @ddl_op_seq;
EXECUTE stmt_op_seq;
DEALLOCATE PREPARE stmt_op_seq;

SET @ddl_stock_op = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='orden_produccion' AND column_name='cantidad_stock') = 0,
  'ALTER TABLE orden_produccion ADD COLUMN cantidad_stock DECIMAL(19,4) NOT NULL DEFAULT 0 COMMENT ''Parte de la OP fabricada para stock sin pedido asociado''',
  'SELECT ''orden_produccion.cantidad_stock ya existe'''
);
PREPARE stmt_stock_op FROM @ddl_stock_op;
EXECUTE stmt_stock_op;
DEALLOCATE PREPARE stmt_stock_op;

SET @ddl_stock_lote = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='lote_produccion' AND column_name='cantidad_stock_programada') = 0,
  'ALTER TABLE lote_produccion ADD COLUMN cantidad_stock_programada DECIMAL(19,4) NOT NULL DEFAULT 0 COMMENT ''Parte del lote para stock sin pedido asociado''',
  'SELECT ''lote_produccion.cantidad_stock_programada ya existe'''
);
PREPARE stmt_stock_lote FROM @ddl_stock_lote;
EXECUTE stmt_stock_lote;
DEALLOCATE PREPARE stmt_stock_lote;

-- Asigna una secuencia inicial determinista a las OP antiguas.
-- Desactiva safe updates solo durante esta migración y lo restaura al final.
SET @safe_updates_anterior = @@SQL_SAFE_UPDATES;
SET SQL_SAFE_UPDATES = 0;
UPDATE orden_produccion o
JOIN (
  SELECT id_orden, ROW_NUMBER() OVER (PARTITION BY id_orden_maestra ORDER BY id_orden) AS posicion
  FROM orden_produccion
  WHERE id_orden_maestra IS NOT NULL
) x ON x.id_orden=o.id_orden
SET o.secuencia_plan=x.posicion
WHERE o.id_orden > 0 AND o.secuencia_plan=0;
SET SQL_SAFE_UPDATES = @safe_updates_anterior;

SET @ddl_horas = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='orden_produccion_tiempo_plan' AND column_name='horas_semana_disponibles') = 0,
  'ALTER TABLE orden_produccion_tiempo_plan ADD COLUMN horas_semana_disponibles DECIMAL(8,2) NOT NULL DEFAULT 48.00 COMMENT ''Horas semanales disponibles por persona en esta etapa''',
  'SELECT ''orden_produccion_tiempo_plan.horas_semana_disponibles ya existe'''
);
PREPARE stmt_horas FROM @ddl_horas;
EXECUTE stmt_horas;
DEALLOCATE PREPARE stmt_horas;

-- Verificación rápida de las columnas agregadas o existentes.
SHOW COLUMNS FROM orden_produccion LIKE 'secuencia_plan';
SHOW COLUMNS FROM orden_produccion_tiempo_plan LIKE 'horas_semana_disponibles';

