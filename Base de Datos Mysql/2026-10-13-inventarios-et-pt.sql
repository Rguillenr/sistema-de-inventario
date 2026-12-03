-- Inventarios de estructura terminada (ET) y producto terminado (PT).
-- P.H. conserva su tabla inventario_ph / registro_inv_ph.
-- Ejecutar una sola vez sobre hrg_construmet_v3 antes de desplegar el backend actualizado.
USE hrg_construmet_v3;

SET @ddl_orden = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'orden_produccion' AND column_name = 'cantidad_stock') = 0,
  'ALTER TABLE orden_produccion ADD COLUMN cantidad_stock DECIMAL(19,4) NOT NULL DEFAULT 0 COMMENT ''Parte de la OP fabricada para stock sin pedido asociado''',
  'SELECT ''orden_produccion.cantidad_stock ya existe'''
);
PREPARE stmt_orden FROM @ddl_orden;
EXECUTE stmt_orden;
DEALLOCATE PREPARE stmt_orden;

SET @ddl_lote = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'lote_produccion' AND column_name = 'cantidad_stock_programada') = 0,
  'ALTER TABLE lote_produccion ADD COLUMN cantidad_stock_programada DECIMAL(19,4) NOT NULL DEFAULT 0 COMMENT ''Parte del lote para stock sin pedido asociado''',
  'SELECT ''lote_produccion.cantidad_stock_programada ya existe'''
);
PREPARE stmt_lote FROM @ddl_lote;
EXECUTE stmt_lote;
DEALLOCATE PREPARE stmt_lote;

CREATE TABLE IF NOT EXISTS inventario_et (
  id_inventario_et BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_orden BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NULL,
  id_lote_key BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(id_lote,0)) STORED,
  cantidad DECIMAL(19,4) NOT NULL DEFAULT 0,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inventario_et),
  UNIQUE KEY ux_et_producto_orden_lote (id_producto,id_orden,id_lote_key),
  KEY ix_et_producto (id_producto),
  KEY ix_et_orden_lote (id_orden,id_lote),
  CONSTRAINT fk_et_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_et_orden FOREIGN KEY (id_orden) REFERENCES orden_produccion(id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_et_lote_orden FOREIGN KEY (id_lote,id_orden) REFERENCES lote_produccion(id_lote,id_orden) ON DELETE RESTRICT,
  CONSTRAINT ck_et_cantidad CHECK (cantidad >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registro_inv_et (
  id_registro_inv_et BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_orden BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NULL,
  id_registro_prod_hab BIGINT UNSIGNED NULL,
  fecha_movimiento DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tipo VARCHAR(30) NOT NULL COMMENT 'ENTRADA_PINTURA, SALIDA_ENSAMBLE, AJUSTE_ENTRADA, AJUSTE_SALIDA, ANULACION',
  cantidad_solicitada DECIMAL(19,4) NOT NULL,
  cantidad_aplicada DECIMAL(19,4) NOT NULL,
  stock_resultante DECIMAL(19,4) NOT NULL,
  id_trabajador BIGINT UNSIGNED NULL,
  clave_idempotencia VARCHAR(100) NULL,
  referencia VARCHAR(100) NULL,
  estado VARCHAR(20) NOT NULL DEFAULT 'REGISTRADO',
  observacion VARCHAR(500) NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_registro_inv_et),
  UNIQUE KEY ux_reginv_et_idempotencia (clave_idempotencia),
  KEY ix_reginv_et_producto_fecha (id_producto,fecha_movimiento),
  KEY ix_reginv_et_orden_lote (id_orden,id_lote),
  KEY ix_reginv_et_avance (id_registro_prod_hab),
  CONSTRAINT fk_reginv_et_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_et_orden FOREIGN KEY (id_orden) REFERENCES orden_produccion(id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_et_lote_orden FOREIGN KEY (id_lote,id_orden) REFERENCES lote_produccion(id_lote,id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_et_avance FOREIGN KEY (id_registro_prod_hab) REFERENCES registro_prod_hab(id_registro_prod_hab) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_et_trabajador FOREIGN KEY (id_trabajador) REFERENCES trabajador(id_trabajador) ON DELETE RESTRICT,
  CONSTRAINT ck_reginv_et_tipo CHECK (tipo IN ('ENTRADA_PINTURA','SALIDA_ENSAMBLE','AJUSTE_ENTRADA','AJUSTE_SALIDA','ANULACION')),
  CONSTRAINT ck_reginv_et_cantidad CHECK (cantidad_solicitada >= 0 AND cantidad_aplicada >= 0 AND cantidad_aplicada <= cantidad_solicitada AND stock_resultante >= 0)
) ENGINE=InnoDB;

-- PT mantiene separado lo reservado para una linea de pedido del stock libre.
-- id_detalle_pedido NULL identifica existencias fabricadas para stock.
CREATE TABLE IF NOT EXISTS inventario_pt (
  id_inventario_pt BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_orden BIGINT UNSIGNED NULL,
  id_lote BIGINT UNSIGNED NULL,
  id_detalle_pedido BIGINT UNSIGNED NULL,
  id_orden_key BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(id_orden,0)) STORED,
  id_lote_key BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(id_lote,0)) STORED,
  id_detalle_key BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(id_detalle_pedido,0)) STORED,
  cantidad DECIMAL(19,4) NOT NULL DEFAULT 0,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inventario_pt),
  UNIQUE KEY ux_pt_origen_destino (id_producto,id_orden_key,id_lote_key,id_detalle_key),
  KEY ix_pt_producto (id_producto),
  KEY ix_pt_pedido (id_detalle_pedido),
  KEY ix_pt_orden_lote (id_orden,id_lote),
  CONSTRAINT fk_pt_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_pt_orden FOREIGN KEY (id_orden) REFERENCES orden_produccion(id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_pt_lote_orden FOREIGN KEY (id_lote,id_orden) REFERENCES lote_produccion(id_lote,id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_pt_detalle_pedido FOREIGN KEY (id_detalle_pedido) REFERENCES pedido_detalle(id_detalle) ON DELETE RESTRICT,
  CONSTRAINT ck_pt_cantidad CHECK (cantidad >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registro_inv_pt (
  id_registro_inv_pt BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_orden BIGINT UNSIGNED NULL,
  id_lote BIGINT UNSIGNED NULL,
  id_detalle_pedido BIGINT UNSIGNED NULL,
  id_registro_prod_hab BIGINT UNSIGNED NULL,
  fecha_movimiento DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tipo VARCHAR(30) NOT NULL COMMENT 'ENTRADA_ENSAMBLE, SALIDA_DESPACHO, AJUSTE_ENTRADA, AJUSTE_SALIDA, ANULACION',
  cantidad_solicitada DECIMAL(19,4) NOT NULL,
  cantidad_aplicada DECIMAL(19,4) NOT NULL,
  stock_resultante DECIMAL(19,4) NOT NULL,
  id_trabajador BIGINT UNSIGNED NULL,
  clave_idempotencia VARCHAR(100) NULL,
  referencia VARCHAR(100) NULL,
  estado VARCHAR(20) NOT NULL DEFAULT 'REGISTRADO',
  observacion VARCHAR(500) NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_registro_inv_pt),
  UNIQUE KEY ux_reginv_pt_idempotencia (clave_idempotencia),
  KEY ix_reginv_pt_producto_fecha (id_producto,fecha_movimiento),
  KEY ix_reginv_pt_pedido (id_detalle_pedido),
  KEY ix_reginv_pt_orden_lote (id_orden,id_lote),
  CONSTRAINT fk_reginv_pt_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_pt_orden FOREIGN KEY (id_orden) REFERENCES orden_produccion(id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_pt_lote_orden FOREIGN KEY (id_lote,id_orden) REFERENCES lote_produccion(id_lote,id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_pt_detalle_pedido FOREIGN KEY (id_detalle_pedido) REFERENCES pedido_detalle(id_detalle) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_pt_avance FOREIGN KEY (id_registro_prod_hab) REFERENCES registro_prod_hab(id_registro_prod_hab) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_pt_trabajador FOREIGN KEY (id_trabajador) REFERENCES trabajador(id_trabajador) ON DELETE RESTRICT,
  CONSTRAINT ck_reginv_pt_tipo CHECK (tipo IN ('ENTRADA_ENSAMBLE','SALIDA_DESPACHO','AJUSTE_ENTRADA','AJUSTE_SALIDA','ANULACION')),
  CONSTRAINT ck_reginv_pt_cantidad CHECK (cantidad_solicitada >= 0 AND cantidad_aplicada >= 0 AND cantidad_aplicada <= cantidad_solicitada AND stock_resultante >= 0)
) ENGINE=InnoDB;
