-- Continuación segura de BOM común por SKU.
-- Usar porque id_producto ya se añadió y la migración se detuvo en el UPDATE
-- por safe update. No volver a ejecutar el ALTER inicial que añadió la columna.
-- Se puede correr con SQL_SAFE_UPDATES activo: los UPDATE incluyen la PK.

SET @db := DATABASE();

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.statistics
   WHERE table_schema=@db AND table_name='producto_detalle' AND index_name='ix_pd_producto_area')=0,
  'ALTER TABLE producto_detalle ADD KEY ix_pd_producto_area (id_producto,area,activo)',
  'SELECT ''ix_pd_producto_area ya existe'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

UPDATE producto_detalle d
JOIN producto_modelo m ON m.id_modelo=d.id_modelo
SET d.id_producto=m.id_producto
WHERE d.id_producto IS NULL AND d.id_producto_detalle>0;

-- Este resultado debe ser cero antes de continuar.
SELECT COUNT(*) AS filas_sin_producto
FROM producto_detalle
WHERE id_producto IS NULL AND id_producto_detalle>0;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema=@db AND table_name='producto_detalle'
     AND column_name='id_modelo' AND is_nullable='NO')=1,
  'ALTER TABLE producto_detalle MODIFY COLUMN id_modelo BIGINT UNSIGNED NULL',
  'SELECT ''id_modelo ya permite NULL'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
   WHERE table_schema=@db AND table_name='producto_detalle'
     AND column_name='id_producto' AND is_nullable='YES')=1,
  'ALTER TABLE producto_detalle MODIFY COLUMN id_producto BIGINT UNSIGNED NOT NULL',
  'SELECT ''id_producto ya es NOT NULL'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.key_column_usage
   WHERE constraint_schema=@db AND table_name='producto_detalle'
     AND constraint_name='fk_pd_producto')=0,
  'ALTER TABLE producto_detalle ADD CONSTRAINT fk_pd_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT',
  'SELECT ''fk_pd_producto ya existe'' AS estado'
);
PREPARE migracion FROM @sql; EXECUTE migracion; DEALLOCATE PREPARE migracion;

-- Copia el BOM común del SKU una sola vez. Ensamblaje permanece ligado al modelo.
INSERT INTO producto_detalle
  (id_producto,id_modelo,id_inventario,area,cantidad_por_unidad,dimension,costo_unitario,activo)
SELECT DISTINCT d.id_producto,NULL,d.id_inventario,d.area,d.cantidad_por_unidad,
       d.dimension,d.costo_unitario,1
FROM producto_detalle d
WHERE d.id_producto_detalle>0 AND d.id_producto IS NOT NULL
  AND d.area IN ('HABILITACION','MECANIZADO','SOLDADURA','PINTURA') AND d.activo=1
  AND NOT EXISTS (
    SELECT 1 FROM producto_detalle c
    WHERE c.id_producto=d.id_producto AND c.id_modelo IS NULL
      AND c.id_inventario=d.id_inventario AND c.area=d.area
      AND c.cantidad_por_unidad <=> d.cantidad_por_unidad
      AND c.dimension <=> d.dimension AND c.costo_unitario <=> d.costo_unitario
      AND c.activo=1
  );

UPDATE producto_detalle
SET activo=0
WHERE id_producto_detalle>0 AND id_modelo IS NOT NULL
  AND area IN ('HABILITACION','MECANIZADO','SOLDADURA','PINTURA') AND activo=1;

SELECT p.sku,d.area,COUNT(*) AS filas_bom
FROM producto_detalle d JOIN producto p ON p.id_producto=d.id_producto
WHERE d.activo=1 GROUP BY p.sku,d.area ORDER BY p.sku,d.area;
