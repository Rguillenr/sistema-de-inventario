-- Agrega un motor demo al producto ficticio ya creado por datos_ficticios_prueba.sql.
-- Requiere haber ejecutado actualizar_compras_stock_y_ensamblaje.sql primero.
-- Ejecutar una sola vez; deja inventario y kardex consistentes.
USE hrg_construmet_v3;
SET NAMES utf8mb4 COLLATE utf8mb4_spanish_ci;
START TRANSACTION;

INSERT INTO inventario_ensamblaje
  (Codigo_Ens,Nombre,Tipo_Componente,Especificaciones,Unidad,StockActual,StockMinimo,Precio_Unitario)
VALUES
  ('DEMO-ENS-MOTOR-001','Motor eléctrico demo','MOTOR','1 HP, trifásico, 220/440 V; especificación ficticia','UND',0,1,180.000000)
ON DUPLICATE KEY UPDATE id_inventario_ensamblaje=LAST_INSERT_ID(id_inventario_ensamblaje);
SET @item_motor_demo := LAST_INSERT_ID();

SET @clave_ajuste_motor := 'DEMO-ENS-AJUSTE-001';
SET @stock_anterior_motor := (SELECT StockActual FROM inventario_ensamblaje WHERE id_inventario_ensamblaje=@item_motor_demo FOR UPDATE);
UPDATE inventario_ensamblaje
SET StockActual=StockActual+13,version=version+1
WHERE id_inventario_ensamblaje=@item_motor_demo
  AND NOT EXISTS (SELECT 1 FROM registro_inv_ensamblaje WHERE clave_idempotencia=@clave_ajuste_motor);
INSERT INTO registro_inv_ensamblaje
  (id_inventario_ensamblaje,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,clave_idempotencia,observacion)
SELECT @item_motor_demo,'AJUSTE_ENTRADA',13,13,@stock_anterior_motor+13,@clave_ajuste_motor,
       'Saldo inicial ficticio para probar consumo de motor en producción.'
WHERE NOT EXISTS (SELECT 1 FROM registro_inv_ensamblaje WHERE clave_idempotencia=@clave_ajuste_motor);

INSERT INTO producto_ensamblaje_detalle (id_producto,id_inventario_ensamblaje,cantidad_por_unidad,observacion)
SELECT p.id_producto,@item_motor_demo,1,'Un motor por unidad del producto demo.'
FROM producto p
WHERE p.Codigo_SKU='DEMO-PRD-VENT-001'
  AND NOT EXISTS (SELECT 1 FROM producto_ensamblaje_detalle d WHERE d.id_producto=p.id_producto AND d.id_inventario_ensamblaje=@item_motor_demo);

COMMIT;

SELECT i.Codigo_Ens,i.Nombre,i.StockActual,i.StockMinimo,d.cantidad_por_unidad,p.Codigo_SKU
FROM inventario_ensamblaje i
JOIN producto_ensamblaje_detalle d ON d.id_inventario_ensamblaje=i.id_inventario_ensamblaje AND d.activo=TRUE
JOIN producto p ON p.id_producto=d.id_producto
WHERE i.Codigo_Ens='DEMO-ENS-MOTOR-001' AND p.Codigo_SKU='DEMO-PRD-VENT-001';
