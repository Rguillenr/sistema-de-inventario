-- Migracion de datos maestros desde hrg_construmet_v3 hacia hrgconstrumet.
-- No migra pedidos, avances, PMP, OP, lotes, inventario de produccion ni kardex.
-- Ejecutar una sola vez sobre hrgconstrumet vacia, despues de crear las tablas
-- y de completar los mapeos auxiliares en hrg_construmet_v3.
-- Se copian los saldos actuales de inventario como saldo inicial (no el historial).

-- AJUSTES PARA CONSERVAR LOS VALORES ORIGINALES DEL DUMP.
-- Son DDL: ejecutar una sola vez, antes del bloque de datos.
USE hrgconstrumet;

ALTER TABLE trabajador
  MODIFY area VARCHAR(80) NULL,
  MODIFY estado_laboral VARCHAR(30) NOT NULL DEFAULT 'OTROS';

ALTER TABLE usuario
  ADD COLUMN ultimo_acceso DATETIME NULL AFTER rol,
  ADD COLUMN intentos_fallidos SMALLINT UNSIGNED NOT NULL DEFAULT 0 AFTER ultimo_acceso,
  ADD COLUMN bloqueado_hasta DATETIME NULL AFTER intentos_fallidos,
  ADD COLUMN password_actualizado_en DATETIME NULL AFTER bloqueado_hasta,
  ADD COLUMN debe_cambiar_password TINYINT NOT NULL DEFAULT 0 AFTER password_actualizado_en;

ALTER TABLE producto
  ADD COLUMN tipo VARCHAR(50) NULL AFTER rubro,
  ADD COLUMN costo_produccion DECIMAL(38,6) NOT NULL DEFAULT 0 AFTER codigo_bom,
  ADD COLUMN precio_unitario DECIMAL(19,6) NOT NULL DEFAULT 0 AFTER costo_produccion,
  ADD COLUMN observaciones VARCHAR(500) NULL AFTER precio_unitario;

ALTER TABLE inventario
  MODIFY tipo_inventario ENUM('ALMACEN','MATERIA_PRIMA','PINTURA','ENSAMBLAJE','PH','SERVICIO') NOT NULL;

ALTER TABLE producto_detalle
  ADD COLUMN m2 VARCHAR(50) NULL AFTER dimension,
  ADD COLUMN mt_lineal VARCHAR(50) NULL AFTER m2,
  ADD COLUMN m2_plancha VARCHAR(50) NULL AFTER mt_lineal,
  ADD COLUMN unidades_por_material DECIMAL(19,4) NOT NULL DEFAULT 0 AFTER m2_plancha;

-- Verificaciones previas: confirmar destino vacio y mapeos resueltos antes de continuar.
SELECT 'destino_actual' AS verificacion, tabla, filas FROM (
  SELECT 'cliente' tabla, COUNT(*) filas FROM hrgconstrumet.cliente
  UNION ALL SELECT 'proveedor', COUNT(*) FROM hrgconstrumet.proveedor
  UNION ALL SELECT 'trabajador', COUNT(*) FROM hrgconstrumet.trabajador
  UNION ALL SELECT 'usuario', COUNT(*) FROM hrgconstrumet.usuario
  UNION ALL SELECT 'inventario', COUNT(*) FROM hrgconstrumet.inventario
  UNION ALL SELECT 'producto', COUNT(*) FROM hrgconstrumet.producto
  UNION ALL SELECT 'producto_modelo', COUNT(*) FROM hrgconstrumet.producto_modelo
  UNION ALL SELECT 'producto_detalle', COUNT(*) FROM hrgconstrumet.producto_detalle
  UNION ALL SELECT 'tiempo_producto', COUNT(*) FROM hrgconstrumet.tiempo_producto
) AS destino;

-- Filas del BOM generico pendientes de asignacion manual de area. No se copian
-- hasta tener area, porque inferirla por texto/categoria podria consumir mal insumos.
SELECT COUNT(*) AS bom_generico_pendiente_area
FROM hrg_construmet_v3.mig_v4_bom_area_map
WHERE area IS NULL;

-- Componentes de ensamblaje que aun no tienen modelo asignado. No se copian.
SELECT COUNT(*) AS bom_ensamblaje_pendiente_modelo
FROM hrg_construmet_v3.mig_v4_bom_ensamblaje_map
WHERE id_modelo_nuevo IS NULL;

-- TIP_INV se conserva: MATERIA PRIMA se normaliza al literal del esquema nuevo.
-- PH y SERVICIO se preservan como categorias maestras; no son avances ni kardex.
SELECT TIP_INV, COUNT(*) AS filas
FROM hrg_construmet_v3.inventario
GROUP BY TIP_INV ORDER BY TIP_INV;

-- Si cualquiera de las tablas destino del bloque anterior tiene filas, detenerse
-- y vaciar/recrear hrgconstrumet antes de importar para no duplicar datos.

START TRANSACTION;

INSERT INTO hrgconstrumet.cliente
  (id_cliente,codigo,razon_social,ruc,telefono,correo,direccion,activo,creado_en,actualizado_en)
SELECT id_cliente,cod_cliente,razon_social,NULLIF(ruc,''),telefono,correo,direccion,activo,creado_en,actualizado_en
FROM hrg_construmet_v3.cliente;

INSERT INTO hrgconstrumet.proveedor
  (id_proveedor,razon_social,ruc,contacto,telefono,correo,direccion,activo,creado_en,actualizado_en)
SELECT id_proveedor,razon_social,NULLIF(ruc,''),contacto,telefono,correo,direccion,activo,creado_en,actualizado_en
FROM hrg_construmet_v3.proveedor;

INSERT INTO hrgconstrumet.trabajador
  (id_trabajador,codigo,dni,nombres,apellidos,area,estado_laboral,activo,telefono,correo,fecha_ingreso,creado_en,actualizado_en)
SELECT id_trabajador,codigo,NULLIF(dni,''),nombres,apellidos,area,estado_laboral,activo,telefono,correo,fecha_ingreso,creado_en,actualizado_en
FROM hrg_construmet_v3.trabajador;

INSERT INTO hrgconstrumet.usuario
  (id_usuario,id_trabajador,nombre_usuario,password_hash,rol,ultimo_acceso,intentos_fallidos,bloqueado_hasta,password_actualizado_en,debe_cambiar_password,activo,creado_en,actualizado_en)
SELECT id_usuario,id_trabajador,nombre_usuario,password_hash,rol,ultimo_acceso,intentos_fallidos,bloqueado_hasta,password_actualizado_en,debe_cambiar_password,activo,creado_en,actualizado_en
FROM hrg_construmet_v3.usuario;

INSERT INTO hrgconstrumet.inventario
  (id_inventario,codigo,nombre,tipo_inventario,familia,categoria,subcategoria,tipo_componente,especificaciones,unidad,cantidad_por_unidad,stock_actual,stock_minimo,costo_unitario,activo,creado_en,actualizado_en)
SELECT id_inventario,Codigo_Inv,Nombre,
       CASE TIP_INV WHEN 'MATERIA PRIMA' THEN 'MATERIA_PRIMA' ELSE TIP_INV END,
       NULLIF(FAMILIA,''),NULLIF(CATEGORIA,''),SUBCATEGORIA,Tipo_Componente,Especificaciones,Unidad,
       Mts_Und,StockActual,StockMinimo,Precio_Unitario,activo,creado_en,actualizado_en
FROM hrg_construmet_v3.inventario;

INSERT INTO hrgconstrumet.producto
  (id_producto,sku,nombre,rubro,tipo,descripcion,codigo_plano,codigo_bom,costo_produccion,precio_unitario,observaciones,activo,creado_en,actualizado_en)
SELECT id_producto,Codigo_SKU,Nombre,NULLIF(Rubro,''),Tipo,NULL,COD_Plano,COD_BOM,Costo_Produccion,Precio_Unitario,Observaciones,activo,creado_en,actualizado_en
FROM hrg_construmet_v3.producto;

-- Migra los modelos ya existentes y los modelos base por SKU previamente
-- creados en mig_v4_modelo_map. No genera modelos adicionales en este script.
INSERT INTO hrgconstrumet.producto_modelo
  (id_modelo,id_producto,codigo_modelo,nombre,descripcion,activo,creado_en,actualizado_en)
SELECT mm.id_modelo_nuevo,mm.id_producto,mm.codigo_modelo,mm.nombre_modelo,
       mo.descripcion,COALESCE(mo.activo,1),COALESCE(mo.creado_en,CURRENT_TIMESTAMP),
       COALESCE(mo.actualizado_en,CURRENT_TIMESTAMP)
FROM hrg_construmet_v3.mig_v4_modelo_map mm
LEFT JOIN hrg_construmet_v3.producto_modelo_ensamblaje mo
  ON mo.id_modelo=mm.id_modelo_origen;

-- BOM comun antiguo: cada fila con area validada se replica a cada modelo del SKU.
-- Se mantienen filas repetidas; no se agregan cantidades de componentes iguales.
INSERT INTO hrgconstrumet.producto_detalle
  (id_modelo,id_inventario,area,cantidad_por_unidad,dimension,m2,mt_lineal,m2_plancha,unidades_por_material,costo_unitario,activo,creado_en,actualizado_en)
SELECT mm.id_modelo_nuevo,b.id_inventario,bm.area,b.Cantidad_Usada,b.Dimension,b.m2,b.MtLineal,b.M2Plancha,b.UNDXMAT,b.Cost_Unidad,b.activo,b.creado_en,b.actualizado_en
FROM hrg_construmet_v3.producto_detalle b
JOIN hrg_construmet_v3.mig_v4_bom_area_map bm ON bm.id_pd_origen=b.id_pd
JOIN hrg_construmet_v3.mig_v4_modelo_map mm ON mm.id_producto=b.id_producto
WHERE bm.area IS NOT NULL;

-- BOM de ensamblaje antiguo por SKU, solo para el modelo asignado en el mapeo.
INSERT INTO hrgconstrumet.producto_detalle
  (id_modelo,id_inventario,area,cantidad_por_unidad,dimension,costo_unitario,activo,creado_en,actualizado_en)
SELECT em.id_modelo_nuevo,e.id_inventario,'ENSAMBLAJE',e.cantidad_por_unidad,e.observacion,NULL,e.activo,e.creado_en,e.actualizado_en
FROM hrg_construmet_v3.producto_ensamblaje_detalle e
JOIN hrg_construmet_v3.mig_v4_bom_ensamblaje_map em ON em.id_detalle_ensamblaje_origen=e.id_ped
WHERE em.id_modelo_nuevo IS NOT NULL;

-- Componentes de modelos ya existentes: el mapeo enlaza cada pieza al nuevo modelo.
INSERT INTO hrgconstrumet.producto_detalle
  (id_modelo,id_inventario,area,cantidad_por_unidad,dimension,costo_unitario,activo,creado_en,actualizado_en)
SELECT cm.id_modelo_nuevo,d.id_inventario,'ENSAMBLAJE',cm.cantidad_por_unidad,cm.observacion,NULL,1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM hrg_construmet_v3.producto_modelo_ensamblaje_detalle d
JOIN hrg_construmet_v3.mig_v4_modelo_map mo ON mo.id_modelo_origen=d.id_modelo
JOIN hrg_construmet_v3.mig_v4_modelo_componente_map cm
  ON cm.id_modelo_nuevo=mo.id_modelo_nuevo AND cm.id_inventario=d.id_inventario;

-- Tiempos por SKU: desnormaliza la fila antigua en seis áreas, incluidos los ceros.
INSERT INTO hrgconstrumet.tiempo_producto (id_producto,area,horas_hombre_por_unidad,activo)
SELECT id_producto,'HABILITACION',teh,activo FROM hrg_construmet_v3.tiempo_producto
UNION ALL SELECT id_producto,'MECANIZADO',tem,activo FROM hrg_construmet_v3.tiempo_producto
UNION ALL SELECT id_producto,'SOLDADURA',tes,activo FROM hrg_construmet_v3.tiempo_producto
UNION ALL SELECT id_producto,'PINTURA',tep,activo FROM hrg_construmet_v3.tiempo_producto
UNION ALL SELECT id_producto,'ENSAMBLAJE',tee,activo FROM hrg_construmet_v3.tiempo_producto
UNION ALL SELECT id_producto,'DESPACHO',ted,activo FROM hrg_construmet_v3.tiempo_producto;

COMMIT;

-- Conteos para comprobar el traspaso de datos maestros.
SELECT 'cliente' tabla,COUNT(*) filas FROM hrgconstrumet.cliente
UNION ALL SELECT 'proveedor',COUNT(*) FROM hrgconstrumet.proveedor
UNION ALL SELECT 'trabajador',COUNT(*) FROM hrgconstrumet.trabajador
UNION ALL SELECT 'usuario',COUNT(*) FROM hrgconstrumet.usuario
UNION ALL SELECT 'inventario',COUNT(*) FROM hrgconstrumet.inventario
UNION ALL SELECT 'producto',COUNT(*) FROM hrgconstrumet.producto
UNION ALL SELECT 'producto_modelo',COUNT(*) FROM hrgconstrumet.producto_modelo
UNION ALL SELECT 'producto_detalle',COUNT(*) FROM hrgconstrumet.producto_detalle
UNION ALL SELECT 'tiempo_producto',COUNT(*) FROM hrgconstrumet.tiempo_producto;
