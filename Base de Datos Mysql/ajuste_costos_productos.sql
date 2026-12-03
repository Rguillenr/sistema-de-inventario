-- HRG Construmet - recalculo de costos del catalogo de productos
-- Formula acordada: subtotal de una linea = Cantidad_Usada * Cost_Unidad.
-- Costo_Produccion del producto = suma de subtotales del BOM activo.
-- Ejecutar en la base correcta (hrg_construmet_v3) despues de guardar una copia.

START TRANSACTION;

UPDATE producto_detalle
SET Costo_Completo = ROUND(Cantidad_Usada * Cost_Unidad, 4)
WHERE id_pd > 0;

UPDATE producto p
SET p.Costo_Produccion = (
    SELECT COALESCE(SUM(d.Costo_Completo), 0)
    FROM producto_detalle d
    WHERE d.id_producto = p.id_producto
      AND d.activo = 1
)
WHERE p.id_producto > 0;

COMMIT;

-- Verificacion: estas consultas no modifican datos.
SELECT p.id_producto, p.Codigo_SKU, p.Nombre, p.Costo_Produccion,
       COALESCE(SUM(d.Costo_Completo), 0) AS total_bom_activo
FROM producto p
LEFT JOIN producto_detalle d
       ON d.id_producto = p.id_producto AND d.activo = 1
WHERE p.id_producto > 0
GROUP BY p.id_producto, p.Codigo_SKU, p.Nombre, p.Costo_Produccion
HAVING ABS(p.Costo_Produccion - COALESCE(SUM(d.Costo_Completo), 0)) > 0.0001;

-- Si el SELECT anterior no devuelve filas, los costos quedan cuadrados.
