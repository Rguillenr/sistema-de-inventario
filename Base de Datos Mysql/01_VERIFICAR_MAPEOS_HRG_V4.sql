-- HRG Construmet — diagnóstico previo a la migración V4
-- Solo lectura. Ejecutar en hrg_construmet_v3.
-- No altera las tablas operativas ni borra datos.

USE hrg_construmet_v3;

-- Resumen de tablas auxiliares creadas para preparar los mapeos.
SELECT 'modelo' AS mapa, COUNT(*) AS filas,
       SUM(id_modelo_origen IS NULL) AS pendientes
FROM mig_v4_modelo_map
UNION ALL
SELECT 'area_bom', COUNT(*), SUM(area IS NULL OR asignado_manualmente = 0)
FROM mig_v4_bom_area_map
UNION ALL
SELECT 'componentes_modelo', COUNT(*), SUM(id_modelo_nuevo IS NULL)
FROM mig_v4_modelo_componente_map
UNION ALL
SELECT 'bom_ensamblaje', COUNT(*), SUM(id_modelo_nuevo IS NULL)
FROM mig_v4_bom_ensamblaje_map
UNION ALL
SELECT 'modelo_pedido', COUNT(*), SUM(id_modelo_nuevo IS NULL OR asignado_manualmente = 0)
FROM mig_v4_pedido_modelo_map;

-- Productos con más de un modelo para validar que los detalles de pedido
-- antiguos se asignaron al modelo correcto.
SELECT m.id_producto, p.sku, p.nombre, m.id_modelo_nuevo,
       m.codigo_modelo, m.nombre_modelo, m.id_modelo_origen, m.es_modelo_base
FROM mig_v4_modelo_map m
JOIN producto p ON p.id_producto = m.id_producto
ORDER BY p.sku, m.codigo_modelo;

-- Filas antiguas del BOM que todavía no tienen área asignada.
SELECT b.id_pd_origen, b.id_producto, p.sku, p.nombre,
       b.id_inventario, i.codigo AS codigo_insumo, i.nombre AS insumo,
       i.TIP_INV, b.area, b.asignado_manualmente
FROM mig_v4_bom_area_map b
JOIN producto p ON p.id_producto = b.id_producto
JOIN inventario i ON i.id_inventario = b.id_inventario
WHERE b.area IS NULL OR b.asignado_manualmente = 0
ORDER BY p.sku, b.id_pd_origen;

-- Componentes BOM de ensamblaje antiguos cuyo modelo todavía no se definió.
SELECT e.id_detalle_ensamblaje_origen, e.id_producto, p.sku, p.nombre,
       e.id_inventario, i.codigo AS codigo_insumo, i.nombre AS insumo,
       e.cantidad_por_unidad, e.observacion
FROM mig_v4_bom_ensamblaje_map e
JOIN producto p ON p.id_producto = e.id_producto
JOIN inventario i ON i.id_inventario = e.id_inventario
WHERE e.id_modelo_nuevo IS NULL
ORDER BY p.sku, e.id_detalle_ensamblaje_origen;

-- Detalles de pedido que todavía requieren selección manual de modelo.
SELECT d.id_detalle AS id_detalle_origen, d.id_pedido, pe.codigo_pedido,
       d.id_producto, p.sku, p.nombre, d.modelo_texto_origen,
       d.cantidad, d.cantidad_atendida, pm.id_modelo_nuevo,
       pm.asignado_manualmente
FROM mig_v4_pedido_modelo_map pm
JOIN pedido_detalle d ON d.id_detalle = pm.id_detalle_origen
JOIN pedido pe ON pe.id_pedido = d.id_pedido
JOIN producto p ON p.id_producto = d.id_producto
WHERE pm.id_modelo_nuevo IS NULL OR pm.asignado_manualmente = 0
ORDER BY pe.codigo_pedido, d.id_detalle;

-- La cantidad atendida se recalculará desde despachos verificables.
-- El dump del 2026-10-19 no contiene movimientos en registro_inv_pt.
SELECT COUNT(*) AS despachos_pt_verificables
FROM registro_inv_pt;

-- Avances de prueba que se conservarán marcados como TEST en el nuevo historial.
SELECT COUNT(*) AS avances_test,
       MIN(id_registro_prod_hab) AS primer_id,
       MAX(id_registro_prod_hab) AS ultimo_id
FROM registro_prod_hab
WHERE codigo_lote LIKE 'TEST100%'
   OR observacion LIKE '%TEST100%';
