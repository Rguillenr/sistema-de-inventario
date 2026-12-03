-- Datos ficticios de demostracion para HRG Construmet.
-- IMPORTANTE: ejecutar una sola vez sobre hrg_construmet_v3.
-- Agrega filas con prefijo DEMO_; no borra ni modifica los datos existentes.
-- Inserta un flujo completo: cliente -> 3 pedidos -> 2 OCs para un pedido ->
-- recepciones parciales -> kardex -> OP consolidada -> 2 lotes -> PH.

USE hrg_construmet_v3;
SET NAMES utf8mb4 COLLATE utf8mb4_spanish_ci;
START TRANSACTION;

-- 1. Personal, clientes y proveedores
INSERT INTO trabajador
  (codigo,dni,nombres,apellidos,cargo,area,correo,telefono,fecha_ingreso,activo)
VALUES
  ('DEMO-TRAB-001','DEMO900001','Carlos','Rojas Demo','JEFE DE PLANTA','ADMINISTRATIVO','carlos.rojas.demo@example.test','900000001',CURRENT_DATE - INTERVAL 2 YEAR,TRUE),
  ('DEMO-TRAB-002','DEMO900002','Lucia','Vega Demo','OPERARIA','HABILITACI?N','lucia.vega.demo@example.test','900000002',CURRENT_DATE - INTERVAL 1 YEAR,TRUE),
  ('DEMO-TRAB-003','DEMO900003','Marco','Diaz Demo','OPERARIO','MECANIZADO','marco.diaz.demo@example.test','900000003',CURRENT_DATE - INTERVAL 8 MONTH,TRUE);
SET @trab_jefe := (SELECT id_trabajador FROM trabajador WHERE codigo='DEMO-TRAB-001');
SET @trab_habilitado := (SELECT id_trabajador FROM trabajador WHERE codigo='DEMO-TRAB-002');
SET @trab_mecanizado := (SELECT id_trabajador FROM trabajador WHERE codigo='DEMO-TRAB-003');

INSERT INTO cliente (cod_cliente,razon_social,ruc,correo,telefono,direccion,activo)
VALUES
 ('DEMO-CLI-001','Cliente Industrial Demo S.A.C.','DEMO-RUC-CLI-001','compras@cliente-demo.example.test','901000001','Lima - direccion ficticia',TRUE),
 ('DEMO-CLI-002','Servicios Mineros Demo S.A.C.','DEMO-RUC-CLI-002','contacto@mineria-demo.example.test','901000002','Arequipa - direccion ficticia',TRUE);
SET @cli1 := (SELECT id_cliente FROM cliente WHERE cod_cliente='DEMO-CLI-001');
SET @cli2 := (SELECT id_cliente FROM cliente WHERE cod_cliente='DEMO-CLI-002');

INSERT INTO proveedor (ruc,razon_social,rubro,contacto,correo,telefono,direccion,activo)
VALUES
 ('DEMO-RUC-PROV-001','Aceros Demo S.A.C.','ACEROS','Ana Proveedora','ventas@aceros-demo.example.test','902000001','Lima - direccion ficticia',TRUE),
 ('DEMO-RUC-PROV-002','Suministros Demo S.A.C.','SUMINISTROS','Luis Proveedor','pedidos@suministros-demo.example.test','902000002','Callao - direccion ficticia',TRUE);
SET @prov1 := (SELECT id_proveedor FROM proveedor WHERE ruc='DEMO-RUC-PROV-001');
SET @prov2 := (SELECT id_proveedor FROM proveedor WHERE ruc='DEMO-RUC-PROV-002');

-- 2. Articulos de inventario y producto terminado de prueba
INSERT INTO inventario
 (Codigo_Inv,Nombre,TIP_INV,FAMILIA,CATEGORIA,SUBCATEGORIA,Unidad,Mts_Und,StockActual,StockMinimo,Precio_Unitario,activo)
VALUES
 ('DEMO-MP-CHAPA-001','Chapa de acero demo 2 mm','MATERIA PRIMA','ACEROS','CHAPA','2 MM','PLANCHA',1,0,2,45.000000,TRUE),
 ('DEMO-MP-PINTURA-001','Pintura industrial demo','ALMACÉN','PINTURA','PINTURA','ESMALTE','GALON',1,0,1,38.000000,TRUE),
 ('DEMO-PT-VENT-001','Ventilador industrial demo terminado','ALMACÉN','PRODUCTO TERMINADO','VENTILACION','VENTILADOR','UND',1,0,0,250.000000,TRUE);
SET @inv_chapa := (SELECT id_inventario FROM inventario WHERE Codigo_Inv='DEMO-MP-CHAPA-001');
SET @inv_pintura := (SELECT id_inventario FROM inventario WHERE Codigo_Inv='DEMO-MP-PINTURA-001');
SET @inv_final := (SELECT id_inventario FROM inventario WHERE Codigo_Inv='DEMO-PT-VENT-001');

INSERT INTO producto
 (id_inventario,Codigo_SKU,Nombre,Rubro,Tipo,Costo_Produccion,Precio_Unitario,Observaciones,COD_BOM,COD_Plano,activo)
VALUES
 (@inv_final,'DEMO-PRD-VENT-001','Ventilador industrial demo','VENTILACION','FABRICADO',250.000000,390.000000,'Producto ficticio para validar flujo de pedidos y lotes','DEMO-BOM-001','DEMO-PLANO-001',TRUE);
SET @producto := (SELECT id_producto FROM producto WHERE Codigo_SKU='DEMO-PRD-VENT-001');

INSERT INTO producto_detalle
 (id_producto,id_inventario,Cantidad_Usada,Dimension,Cant_Pzas,UNDXMAT,Cost_Unidad,Costo_Completo,activo)
VALUES
 (@producto,@inv_chapa,1.0000,'1 plancha por unidad',1.0000,1.0000,45.000000,45.0000,TRUE),
 (@producto,@inv_pintura,0.2000,'0.20 galon por unidad',0.2000,1.0000,38.000000,7.6000,TRUE);

INSERT INTO tiempo_producto (id_producto,teh,tem,tes,tep,tee,ted,activo)
VALUES (@producto,0.5000,0.7500,1.0000,0.5000,0.7500,0.2500,TRUE);

-- 3. Tres pedidos del mismo producto: 2 + 8 + 3 unidades = 13.
INSERT INTO pedido (codigo_pedido,id_cliente,fecha_emision,fecha_requerimiento,estado,observacion,activo)
VALUES
 ('DEMO-PED-001',@cli1,CURRENT_DATE - INTERVAL 12 DAY,CURRENT_DATE + INTERVAL 20 DAY,'REGISTRADO','Pedido ficticio 1; comparte producto con pedidos 2 y 3.',TRUE),
 ('DEMO-PED-002',@cli1,CURRENT_DATE - INTERVAL 10 DAY,CURRENT_DATE + INTERVAL 25 DAY,'REGISTRADO','Pedido ficticio 2; cantidad mayor.',TRUE),
 ('DEMO-PED-003',@cli2,CURRENT_DATE - INTERVAL 8 DAY,CURRENT_DATE + INTERVAL 30 DAY,'REGISTRADO','Pedido ficticio 3; comparte OP consolidada.',TRUE);
SET @ped1 := (SELECT id_pedido FROM pedido WHERE codigo_pedido='DEMO-PED-001');
SET @ped2 := (SELECT id_pedido FROM pedido WHERE codigo_pedido='DEMO-PED-002');
SET @ped3 := (SELECT id_pedido FROM pedido WHERE codigo_pedido='DEMO-PED-003');

INSERT INTO pedido_detalle (id_pedido,id_producto,cantidad,cantidad_atendida,precio_unitario,activo)
VALUES (@ped1,@producto,2,0,390.000000,TRUE),
       (@ped2,@producto,8,0,390.000000,TRUE),
       (@ped3,@producto,3,0,390.000000,TRUE);
SET @det1 := (SELECT id_detalle FROM pedido_detalle WHERE id_pedido=@ped1 AND id_producto=@producto);
SET @det2 := (SELECT id_detalle FROM pedido_detalle WHERE id_pedido=@ped2 AND id_producto=@producto);
SET @det3 := (SELECT id_detalle FROM pedido_detalle WHERE id_pedido=@ped3 AND id_producto=@producto);

-- 4. Dos ordenes de compra distintas para el mismo pedido. Las compras
-- pueden llegar parcialmente y cada recepcion guarda fecha y precio real.
INSERT INTO orden_compra (id_pedido,id_proveedor,codigo,fecha,estado,observacion,activo)
VALUES
 (@ped1,@prov1,'DEMO-OC-001',CURRENT_DATE - INTERVAL 6 DAY,'COMPLETADA','Primera compra para cubrir materiales del pedido 1.',TRUE),
 (@ped1,@prov2,'DEMO-OC-002',CURRENT_DATE - INTERVAL 3 DAY,'COMPLETADA','Segunda compra, otro proveedor y fecha para el mismo pedido.',TRUE);
SET @oc1 := (SELECT id_orden_compra FROM orden_compra WHERE codigo='DEMO-OC-001');
SET @oc2 := (SELECT id_orden_compra FROM orden_compra WHERE codigo='DEMO-OC-002');

INSERT INTO detalle_orden_compra (id_orden_compra,id_inventario,cantidad_solicitada,precio_unitario_estimado,observacion)
VALUES (@oc1,@inv_chapa,15,46.000000,'Chapa necesaria para la OP consolidada.'),
       (@oc2,@inv_pintura,3,39.000000,'Pintura necesaria para la OP consolidada.');
SET @doc_chapa := (SELECT id_detalle_oc FROM detalle_orden_compra WHERE id_orden_compra=@oc1 AND id_inventario=@inv_chapa);
SET @doc_pintura := (SELECT id_detalle_oc FROM detalle_orden_compra WHERE id_orden_compra=@oc2 AND id_inventario=@inv_pintura);

-- Recepcion de chapa en dos partes (6 y 9); pintura recibida en una entrega.
INSERT INTO compras (id_detalle_oc,id_proveedor,fecha,numero_documento,clave_idempotencia,cantidad,precio_unitario,subtotal,observacion,activo)
VALUES (@doc_chapa,@prov1,CURRENT_DATE - INTERVAL 5 DAY,'DEMO-FACT-001-A','DEMO-COMPRA-001-A',6,46.000000,276.00,'Primera recepcion parcial de chapa.',TRUE);
SET @compra_chapa_a := LAST_INSERT_ID();
INSERT INTO registro_inv (id_inventario,fecha_movimiento,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_compra,referencia,clave_idempotencia,estado,observacion)
VALUES (@inv_chapa,CURRENT_DATE - INTERVAL 5 DAY,'ENTRADA_COMPRA',6,6,6,@compra_chapa_a,'DEMO-FACT-001-A','DEMO-MOV-001-A','REGISTRADO','Entrada ficticia por primera recepcion.');

INSERT INTO compras (id_detalle_oc,id_proveedor,fecha,numero_documento,clave_idempotencia,cantidad,precio_unitario,subtotal,observacion,activo)
VALUES (@doc_chapa,@prov1,CURRENT_DATE - INTERVAL 2 DAY,'DEMO-FACT-001-B','DEMO-COMPRA-001-B',9,47.000000,423.00,'Segunda recepcion parcial de chapa; precio real diferente.',TRUE);
SET @compra_chapa_b := LAST_INSERT_ID();
INSERT INTO registro_inv (id_inventario,fecha_movimiento,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_compra,referencia,clave_idempotencia,estado,observacion)
VALUES (@inv_chapa,CURRENT_DATE - INTERVAL 2 DAY,'ENTRADA_COMPRA',9,9,15,@compra_chapa_b,'DEMO-FACT-001-B','DEMO-MOV-001-B','REGISTRADO','Entrada ficticia por segunda recepcion.');

INSERT INTO compras (id_detalle_oc,id_proveedor,fecha,numero_documento,clave_idempotencia,cantidad,precio_unitario,subtotal,observacion,activo)
VALUES (@doc_pintura,@prov2,CURRENT_DATE - INTERVAL 1 DAY,'DEMO-FACT-002-A','DEMO-COMPRA-002-A',3,39.000000,117.00,'Recepcion ficticia completa de pintura.',TRUE);
SET @compra_pintura := LAST_INSERT_ID();
INSERT INTO registro_inv (id_inventario,fecha_movimiento,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_compra,referencia,clave_idempotencia,estado,observacion)
VALUES (@inv_pintura,CURRENT_DATE - INTERVAL 1 DAY,'ENTRADA_COMPRA',3,3,3,@compra_pintura,'DEMO-FACT-002-A','DEMO-MOV-002-A','REGISTRADO','Entrada ficticia por recepcion de pintura.');

UPDATE inventario SET StockActual=15 WHERE id_inventario=@inv_chapa;
UPDATE inventario SET StockActual=3 WHERE id_inventario=@inv_pintura;

-- 5. Una orden maestra y una OP consolidan los 3 pedidos (13 unidades).
INSERT INTO orden_maestra_produccion
 (codigo,descripcion,prioridad,fecha_planificada_inicio,fecha_objetivo,secuencia_plan,estado,id_responsable,observacion)
VALUES
 ('DEMO-OMP-001','Lote de ventiladores para tres pedidos','ALTA',CURRENT_DATE,CURRENT_DATE + INTERVAL 15 DAY,1,'PROGRAMADA',@trab_jefe,'Orden maestra ficticia para pruebas.');
SET @maestra := LAST_INSERT_ID();

INSERT INTO orden_produccion
 (id_orden_maestra,id_producto,prioridad,tipo_produccion,cantidad_programada,cantidad_entregada,fecha_inicio,fecha_entrega,estado,activo)
VALUES (@maestra,@producto,'ALTA','FABRICACION',13,0,CURRENT_DATE,CURRENT_DATE + INTERVAL 15 DAY,'PROGRAMADA',TRUE);
SET @orden := LAST_INSERT_ID();

INSERT INTO asignacion_op_pedido (id_orden,id_detalle,cantidad_asignada)
VALUES (@orden,@det1,2),(@orden,@det2,8),(@orden,@det3,3);

-- Dos lotes de la misma OP, cada uno distribuido entre los pedidos.
INSERT INTO lote_produccion (id_orden,codigo_lote,cantidad_programada,cantidad_producida,fecha_inicio,estado,observacion)
VALUES (@orden,'DEMO-LOTE-001',5,0,NULL,'PROGRAMADO','Lote 1 de la OP consolidada.'),
       (@orden,'DEMO-LOTE-002',8,0,NULL,'PROGRAMADO','Lote 2 de la OP consolidada.');
SET @lote1 := (SELECT id_lote FROM lote_produccion WHERE codigo_lote='DEMO-LOTE-001');
SET @lote2 := (SELECT id_lote FROM lote_produccion WHERE codigo_lote='DEMO-LOTE-002');
INSERT INTO asignacion_lote_pedido (id_lote,id_detalle,cantidad_asignada)
VALUES (@lote1,@det1,2),(@lote1,@det2,3),
       (@lote2,@det2,5),(@lote2,@det3,3);

-- Instantanea de tiempos por etapa (horas-hombre para 13 unidades).
INSERT INTO orden_produccion_tiempo_plan
 (id_orden,etapa,horas_por_unidad,horas_hombre_estimadas,trabajadores_planeados)
VALUES
 (@orden,'HABILITADO',0.5000,6.5000,1),
 (@orden,'MECANIZADO',0.7500,9.7500,1),
 (@orden,'SOLDADURA',1.0000,13.0000,2),
 (@orden,'PINTURA',0.5000,6.5000,1),
 (@orden,'ENSAMBLAJE',0.7500,9.7500,2),
 (@orden,'DESPACHO',0.2500,3.2500,1);

INSERT INTO asignacion_produccion
 (id_orden,id_lote,id_trabajador,etapa,area,fecha_turno,horas_planificadas,horas_reales,tipo_horas,estado)
VALUES
 (@orden,@lote1,@trab_habilitado,'HABILITADO','HABILITADO',CURRENT_DATE,4.00,NULL,'ORDINARIAS','PLANIFICADA'),
 (@orden,@lote2,@trab_mecanizado,'MECANIZADO','MECANIZADO',CURRENT_DATE,6.00,NULL,'ORDINARIAS','PLANIFICADA');

-- La OP y sus lotes quedan programados, sin consumos ni avances ficticios.
-- Al iniciarla desde el backend, este debe descontar el BOM y crear el kardex;
-- luego los avances reales del proceso construirán los saldos PH por etapa.

-- Asistencia ficticia de hoy; no crea cuenta de usuario ni credenciales.
INSERT INTO asistencia_personal
 (id_trabajador,fecha_turno,numero_turno,estado,fecha_hora_entrada,fecha_hora_salida,observacion,registrado_por)
VALUES
 (@trab_habilitado,CURRENT_DATE,1,'PRESENTE',NOW() - INTERVAL 4 HOUR,NOW() - INTERVAL 1 HOUR,'Asistencia ficticia de demostracion.',NULL),
 (@trab_mecanizado,CURRENT_DATE,1,'PRESENTE',NOW() - INTERVAL 4 HOUR,NOW() - INTERVAL 1 HOUR,'Asistencia ficticia de demostracion.',NULL);

COMMIT;

-- Comprobacion visual del flujo creado
SELECT p.codigo_pedido, c.razon_social AS cliente, pd.cantidad, pr.Codigo_SKU,
       om.codigo AS orden_maestra, op.id_orden, op.cantidad_programada,
       lp.codigo_lote, lp.cantidad_programada AS cantidad_lote
FROM pedido p
JOIN cliente c ON c.id_cliente=p.id_cliente
JOIN pedido_detalle pd ON pd.id_pedido=p.id_pedido
JOIN producto pr ON pr.id_producto=pd.id_producto
JOIN asignacion_op_pedido aop ON aop.id_detalle=pd.id_detalle
JOIN orden_produccion op ON op.id_orden=aop.id_orden
JOIN orden_maestra_produccion om ON om.id_orden_maestra=op.id_orden_maestra
JOIN asignacion_lote_pedido alp ON alp.id_detalle=pd.id_detalle
JOIN lote_produccion lp ON lp.id_lote=alp.id_lote
WHERE p.codigo_pedido LIKE 'DEMO-PED-%'
ORDER BY p.codigo_pedido,lp.codigo_lote;

SELECT oc.codigo AS orden_compra, prov.razon_social AS proveedor, co.fecha,
       inv.Codigo_Inv, co.cantidad, co.precio_unitario, co.subtotal
FROM compras co
JOIN detalle_orden_compra doc ON doc.id_detalle_oc=co.id_detalle_oc
JOIN orden_compra oc ON oc.id_orden_compra=doc.id_orden_compra
JOIN proveedor prov ON prov.id_proveedor=co.id_proveedor
JOIN inventario inv ON inv.id_inventario=doc.id_inventario
WHERE oc.codigo IN ('DEMO-OC-001','DEMO-OC-002')
ORDER BY co.fecha,co.id_compra;
