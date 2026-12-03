-- MIGRACION DE ESQUEMA para una base ya creada con el SQL consolidado.
-- Ejecutar una sola vez en hrg_construmet_v3 antes de usar los nuevos endpoints.
-- No borra ni cambia las filas existentes. No se ha ejecutado contra Aiven.

USE hrg_construmet_v3;

CREATE TABLE inventario_ensamblaje (
  id_inventario_ensamblaje BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  Codigo_Ens VARCHAR(50) NOT NULL,
  Nombre VARCHAR(200) NOT NULL,
  Tipo_Componente VARCHAR(80) NOT NULL,
  Especificaciones VARCHAR(1000) NULL,
  Unidad VARCHAR(20) NOT NULL DEFAULT 'UND',
  StockActual DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
  StockMinimo DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
  Precio_Unitario DECIMAL(19,6) NOT NULL DEFAULT 0.000000,
  activo BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inventario_ensamblaje),
  UNIQUE KEY ux_inv_ens_codigo (Codigo_Ens),
  KEY ix_inv_ens_nombre (Nombre),
  KEY ix_inv_ens_tipo (Tipo_Componente),
  CONSTRAINT ck_inv_ens_stock CHECK (StockActual >= 0),
  CONSTRAINT ck_inv_ens_minimo CHECK (StockMinimo >= 0),
  CONSTRAINT ck_inv_ens_precio CHECK (Precio_Unitario >= 0)
) ENGINE=InnoDB;

CREATE TABLE producto_ensamblaje_detalle (
  id_ped BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_inventario_ensamblaje BIGINT UNSIGNED NOT NULL,
  cantidad_por_unidad DECIMAL(19,4) NOT NULL,
  observacion VARCHAR(250) NULL,
  activo BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_ped),
  UNIQUE KEY ux_bom_ens_producto_componente (id_producto,id_inventario_ensamblaje),
  CONSTRAINT fk_bom_ens_producto FOREIGN KEY (id_producto) REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_bom_ens_item FOREIGN KEY (id_inventario_ensamblaje) REFERENCES inventario_ensamblaje(id_inventario_ensamblaje) ON DELETE RESTRICT,
  CONSTRAINT ck_bom_ens_cantidad CHECK (cantidad_por_unidad > 0)
) ENGINE=InnoDB;

ALTER TABLE orden_compra
  MODIFY COLUMN id_pedido BIGINT UNSIGNED NULL COMMENT 'NULL identifica compra para stock, sin pedido cliente';

ALTER TABLE detalle_orden_compra
  MODIFY COLUMN id_inventario BIGINT UNSIGNED NULL,
  ADD COLUMN id_inventario_ensamblaje BIGINT UNSIGNED NULL AFTER id_inventario,
  ADD KEY ix_detalle_oc_inv_ens (id_inventario_ensamblaje),
  ADD CONSTRAINT fk_detalle_oc_inv_ens FOREIGN KEY (id_inventario_ensamblaje)
    REFERENCES inventario_ensamblaje(id_inventario_ensamblaje) ON DELETE RESTRICT,
  ADD CONSTRAINT ck_detalle_oc_recurso CHECK (
    (id_inventario IS NOT NULL AND id_inventario_ensamblaje IS NULL)
    OR (id_inventario IS NULL AND id_inventario_ensamblaje IS NOT NULL)
  );

CREATE TABLE registro_inv_ensamblaje (
  id_registro_inv_ensamblaje BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_inventario_ensamblaje BIGINT UNSIGNED NOT NULL,
  fecha_movimiento DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  tipo VARCHAR(25) NOT NULL,
  cantidad_solicitada DECIMAL(19,4) NOT NULL,
  cantidad_aplicada DECIMAL(19,4) NOT NULL,
  stock_resultante DECIMAL(19,4) NOT NULL,
  id_compra BIGINT UNSIGNED NULL,
  id_orden_produccion BIGINT UNSIGNED NULL,
  id_lote BIGINT UNSIGNED NULL,
  id_trabajador BIGINT UNSIGNED NULL,
  referencia VARCHAR(80) NULL,
  clave_idempotencia VARCHAR(80) NULL,
  estado VARCHAR(20) NOT NULL DEFAULT 'REGISTRADO',
  id_registro_anulado BIGINT UNSIGNED NULL,
  observacion VARCHAR(500) NULL,
  version BIGINT NOT NULL DEFAULT 0,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_registro_inv_ensamblaje),
  UNIQUE KEY ux_reginv_ens_idempotencia (clave_idempotencia),
  KEY ix_reginv_ens_item_fecha (id_inventario_ensamblaje,fecha_movimiento),
  KEY ix_reginv_ens_compra (id_compra),
  KEY ix_reginv_ens_orden (id_orden_produccion),
  CONSTRAINT fk_reginv_ens_item FOREIGN KEY (id_inventario_ensamblaje)
    REFERENCES inventario_ensamblaje(id_inventario_ensamblaje) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_ens_compra FOREIGN KEY (id_compra)
    REFERENCES compras(id_compra) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_ens_orden FOREIGN KEY (id_orden_produccion)
    REFERENCES orden_produccion(id_orden) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_ens_lote FOREIGN KEY (id_lote)
    REFERENCES lote_produccion(id_lote) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_ens_trabajador FOREIGN KEY (id_trabajador)
    REFERENCES trabajador(id_trabajador) ON DELETE RESTRICT,
  CONSTRAINT fk_reginv_ens_anulado FOREIGN KEY (id_registro_anulado)
    REFERENCES registro_inv_ensamblaje(id_registro_inv_ensamblaje) ON DELETE RESTRICT,
  CONSTRAINT ck_reginv_ens_tipo CHECK (tipo IN ('ENTRADA_COMPRA','SALIDA_PRODUCCION','AJUSTE_ENTRADA','AJUSTE_SALIDA','DEVOLUCION')),
  CONSTRAINT ck_reginv_ens_cantidades CHECK (
    cantidad_solicitada >= 0 AND cantidad_aplicada >= 0
    AND cantidad_aplicada <= cantidad_solicitada AND stock_resultante >= 0
  ),
  CONSTRAINT ck_reginv_ens_origen CHECK (id_compra IS NULL OR id_orden_produccion IS NULL)
) ENGINE=InnoDB;
