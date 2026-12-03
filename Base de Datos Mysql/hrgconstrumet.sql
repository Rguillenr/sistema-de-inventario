-- HRG Construmet — esquema objetivo desde cero
-- MySQL 8.0.16+ (validado para sintaxis MySQL 8.4)
-- Sin triggers, funciones, procedimientos, eventos ni vistas.
-- Crea solo el esquema/tablas: no elimina bases ni importa datos anteriores.

CREATE DATABASE IF NOT EXISTS hrgconstrumet
  CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;
USE hrgconstrumet;

SET NAMES utf8mb4 COLLATE utf8mb4_spanish_ci;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. Maestros --------------------------------------------------------------
CREATE TABLE IF NOT EXISTS cliente (
  id_cliente BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NULL,
  razon_social VARCHAR(180) NOT NULL,
  ruc VARCHAR(20) NULL,
  contacto VARCHAR(160) NULL,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  direccion VARCHAR(300) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_cliente),
  UNIQUE KEY ux_cliente_codigo (codigo),
  UNIQUE KEY ux_cliente_ruc (ruc),
  KEY ix_cliente_nombre (razon_social),
  CONSTRAINT ck_cliente_nombre CHECK (TRIM(razon_social) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS proveedor (
  id_proveedor BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NULL,
  razon_social VARCHAR(180) NOT NULL,
  ruc VARCHAR(20) NULL,
  contacto VARCHAR(160) NULL,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  direccion VARCHAR(300) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_proveedor),
  UNIQUE KEY ux_proveedor_codigo (codigo),
  UNIQUE KEY ux_proveedor_ruc (ruc),
  KEY ix_proveedor_nombre (razon_social),
  CONSTRAINT ck_proveedor_nombre CHECK (TRIM(razon_social) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS trabajador (
  id_trabajador BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NOT NULL,
  dni VARCHAR(20) NULL,
  nombres VARCHAR(120) NOT NULL,
  apellidos VARCHAR(120) NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO','ADMINISTRACION') NOT NULL,
  estado_laboral ENUM('ACTIVO','INACTIVO','LICENCIA','SUSPENDIDO') NOT NULL DEFAULT 'ACTIVO',
  activo TINYINT NOT NULL DEFAULT 1,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  fecha_ingreso DATE NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_trabajador),
  UNIQUE KEY ux_trabajador_codigo (codigo),
  UNIQUE KEY ux_trabajador_dni (dni),
  KEY ix_trabajador_area_estado (area,activo,estado_laboral),
  CONSTRAINT ck_trabajador_nombres CHECK (TRIM(nombres) <> '' AND TRIM(apellidos) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS usuario (
  id_usuario BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_trabajador BIGINT UNSIGNED NULL,
  nombre_usuario VARCHAR(80) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  rol VARCHAR(40) NOT NULL DEFAULT 'USUARIO',
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_usuario),
  UNIQUE KEY ux_usuario_nombre (nombre_usuario),
  UNIQUE KEY ux_usuario_trabajador (id_trabajador),
  CONSTRAINT fk_usuario_trabajador FOREIGN KEY (id_trabajador)
    REFERENCES trabajador(id_trabajador) ON DELETE RESTRICT,
  CONSTRAINT ck_usuario_password CHECK (CHAR_LENGTH(password_hash) >= 20)
) ENGINE=InnoDB;

-- 2. Productos, modelos absolutos, BOM y tiempos ---------------------------
CREATE TABLE IF NOT EXISTS producto (
  id_producto BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  sku VARCHAR(60) NOT NULL,
  nombre VARCHAR(180) NOT NULL,
  rubro VARCHAR(100) NULL,
  tipo VARCHAR(50) NOT NULL DEFAULT 'FABRICADO',
  observaciones VARCHAR(500) NULL,
  horas_hombre_habilitacion DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  horas_hombre_mecanizado DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  horas_hombre_soldadura DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  horas_hombre_pintura DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  horas_hombre_ensamblaje DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  horas_hombre_despacho DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  descripcion VARCHAR(1000) NULL,
  codigo_plano VARCHAR(80) NULL,
  codigo_bom VARCHAR(80) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_producto),
  UNIQUE KEY ux_producto_sku (sku),
  KEY ix_producto_nombre (nombre),
  KEY ix_producto_rubro (rubro,activo),
  CONSTRAINT ck_producto_texto CHECK (TRIM(sku) <> '' AND TRIM(nombre) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS producto_modelo (
  id_modelo BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  codigo_modelo VARCHAR(80) NOT NULL,
  nombre VARCHAR(200) NOT NULL,
  descripcion VARCHAR(1000) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_modelo),
  UNIQUE KEY ux_modelo_producto_codigo (id_producto,codigo_modelo),
  UNIQUE KEY ux_modelo_producto_par (id_producto,id_modelo),
  KEY ix_modelo_activo (id_producto,activo),
  CONSTRAINT fk_modelo_producto FOREIGN KEY (id_producto)
    REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT ck_modelo_texto CHECK (TRIM(codigo_modelo) <> '' AND TRIM(nombre) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS inventario (
  id_inventario BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(60) NOT NULL,
  nombre VARCHAR(200) NOT NULL,
  tipo_inventario ENUM('ALMACEN','MATERIA_PRIMA','PINTURA','ENSAMBLAJE') NOT NULL,
  familia VARCHAR(100) NULL,
  categoria VARCHAR(100) NULL,
  subcategoria VARCHAR(100) NULL,
  tipo_componente VARCHAR(80) NULL,
  especificaciones VARCHAR(1000) NULL,
  unidad VARCHAR(30) NOT NULL,
  cantidad_por_unidad DECIMAL(15,4) NOT NULL DEFAULT 1.0000,
  stock_actual DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
  stock_minimo DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
  costo_unitario DECIMAL(19,6) NOT NULL DEFAULT 0.000000,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inventario),
  UNIQUE KEY ux_inventario_codigo (codigo),
  KEY ix_inventario_tipo_activo (tipo_inventario,activo),
  KEY ix_inventario_nombre (nombre),
  KEY ix_inventario_clasificacion (familia,categoria,subcategoria),
  CONSTRAINT ck_inventario_valores CHECK (cantidad_por_unidad > 0 AND stock_actual >= 0 AND stock_minimo >= 0 AND costo_unitario >= 0),
  CONSTRAINT ck_inventario_texto CHECK (TRIM(codigo) <> '' AND TRIM(nombre) <> '' AND TRIM(unidad) <> '')
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS producto_detalle (
  id_producto_detalle BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_modelo BIGINT UNSIGNED NOT NULL,
  id_inventario BIGINT UNSIGNED NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') NOT NULL,
  cantidad_por_unidad DECIMAL(19,4) NOT NULL,
  dimension VARCHAR(150) NULL,
  costo_unitario DECIMAL(19,6) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_producto_detalle),
  KEY ix_pd_modelo_area (id_modelo,area,activo),
  KEY ix_pd_inventario (id_inventario),
  CONSTRAINT fk_pd_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_pd_inventario FOREIGN KEY (id_inventario)
    REFERENCES inventario(id_inventario) ON DELETE RESTRICT,
  CONSTRAINT ck_pd_valores CHECK (cantidad_por_unidad > 0 AND (costo_unitario IS NULL OR costo_unitario >= 0))
) ENGINE=InnoDB;


-- 3. Pedidos ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS pedido (
  id_pedido BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_cliente BIGINT UNSIGNED NOT NULL,
  codigo_pedido VARCHAR(60) NOT NULL,
  fecha_emision DATE NOT NULL,
  fecha_requerimiento DATE NULL,
  estado ENUM('REGISTRADO','EN_PRODUCCION','ATENDIDO','CANCELADO') NOT NULL DEFAULT 'REGISTRADO',
  observacion VARCHAR(1000) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_pedido),
  UNIQUE KEY ux_pedido_codigo (codigo_pedido),
  KEY ix_pedido_cliente_fecha (id_cliente,fecha_emision),
  KEY ix_pedido_estado_fecha (estado,fecha_emision),
  CONSTRAINT fk_pedido_cliente FOREIGN KEY (id_cliente)
    REFERENCES cliente(id_cliente) ON DELETE RESTRICT,
  CONSTRAINT ck_pedido_fechas CHECK (fecha_requerimiento IS NULL OR fecha_requerimiento >= fecha_emision)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS pedido_detalle (
  id_detalle_pedido BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pedido BIGINT UNSIGNED NOT NULL,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  precio_unitario DECIMAL(19,6) NULL,
  observacion VARCHAR(500) NULL,
  activo TINYINT NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_detalle_pedido),
  UNIQUE KEY ux_pedido_detalle_rel (id_detalle_pedido,id_pedido,id_producto,id_modelo),
  KEY ix_pedido_detalle_pedido (id_pedido),
  KEY ix_pedido_detalle_producto (id_producto),
  KEY ix_pedido_detalle_modelo (id_modelo),
  CONSTRAINT fk_pedido_detalle_pedido FOREIGN KEY (id_pedido)
    REFERENCES pedido(id_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_pedido_detalle_producto FOREIGN KEY (id_producto)
    REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_pedido_detalle_modelo_producto FOREIGN KEY (id_producto,id_modelo)
    REFERENCES producto_modelo(id_producto,id_modelo) ON DELETE RESTRICT,
  CONSTRAINT ck_pedido_detalle_valores CHECK (cantidad > 0 AND (precio_unitario IS NULL OR precio_unitario >= 0))
) ENGINE=InnoDB;

-- 4. Compras ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS orden_compra (
  id_orden_compra BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_proveedor BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  estado ENUM('BORRADOR','ENVIADA','PARCIAL','RECIBIDA','CANCELADA') NOT NULL DEFAULT 'BORRADOR',
  observacion VARCHAR(1000) NULL,
  creado_por BIGINT UNSIGNED NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_orden_compra),
  UNIQUE KEY ux_orden_compra_codigo (codigo),
  KEY ix_oc_proveedor_fecha (id_proveedor,fecha),
  CONSTRAINT fk_oc_proveedor FOREIGN KEY (id_proveedor)
    REFERENCES proveedor(id_proveedor) ON DELETE RESTRICT,
  CONSTRAINT fk_oc_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS detalle_orden_compra (
  id_detalle_oc BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_orden_compra BIGINT UNSIGNED NOT NULL,
  id_inventario BIGINT UNSIGNED NOT NULL,
  cantidad_solicitada DECIMAL(19,4) NOT NULL,
  comprado TINYINT(1) NOT NULL DEFAULT 0,
  precio_unitario_estimado DECIMAL(19,6) NULL,
  observacion VARCHAR(500) NULL,
  PRIMARY KEY (id_detalle_oc),
  KEY ix_detalle_oc_orden (id_orden_compra),
  KEY ix_detalle_oc_inventario (id_inventario),
  CONSTRAINT fk_detalle_oc_orden FOREIGN KEY (id_orden_compra)
    REFERENCES orden_compra(id_orden_compra) ON DELETE RESTRICT,
  CONSTRAINT fk_detalle_oc_inventario FOREIGN KEY (id_inventario)
    REFERENCES inventario(id_inventario) ON DELETE RESTRICT,
  CONSTRAINT ck_detalle_oc_valores CHECK (cantidad_solicitada > 0 AND (precio_unitario_estimado IS NULL OR precio_unitario_estimado >= 0))
) ENGINE=InnoDB;

-- Recepción de compra. Cada fila corresponde a una recepción, permite parciales.
CREATE TABLE IF NOT EXISTS compras (
  id_compra BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_detalle_oc BIGINT UNSIGNED NOT NULL,
  id_proveedor BIGINT UNSIGNED NOT NULL,
  fecha DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  numero_documento VARCHAR(100) NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  precio_unitario DECIMAL(19,6) NOT NULL,
  subtotal DECIMAL(19,2) NOT NULL,
  observacion VARCHAR(500) NULL,
  recibido_por BIGINT UNSIGNED NULL,
  PRIMARY KEY (id_compra),
  UNIQUE KEY ux_compras_idempotencia (clave_idempotencia),
  KEY ix_compras_detalle_fecha (id_detalle_oc,fecha),
  KEY ix_compras_proveedor (id_proveedor),
  CONSTRAINT fk_compras_detalle FOREIGN KEY (id_detalle_oc)
    REFERENCES detalle_orden_compra(id_detalle_oc) ON DELETE RESTRICT,
  CONSTRAINT fk_compras_proveedor FOREIGN KEY (id_proveedor)
    REFERENCES proveedor(id_proveedor) ON DELETE RESTRICT,
  CONSTRAINT fk_compras_usuario FOREIGN KEY (recibido_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_compras_valores CHECK (cantidad > 0 AND precio_unitario >= 0 AND subtotal >= 0)
) ENGINE=InnoDB;

-- 5. Producción: PMP, OP por SKU, cantidades por modelo y lotes -------------
CREATE TABLE IF NOT EXISTS orden_maestra_produccion (
  id_pmp BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(60) NOT NULL,
  descripcion VARCHAR(200) NULL,
  prioridad ENUM('BAJA','NORMAL','ALTA','URGENTE') NOT NULL DEFAULT 'NORMAL',
  fecha_inicio_planificada DATE NOT NULL,
  fecha_objetivo DATE NULL,
  estado ENUM('PROGRAMADA','EN_PROCESO','COMPLETADA','CANCELADA') NOT NULL DEFAULT 'PROGRAMADA',
  observacion VARCHAR(1000) NULL,
  creado_por BIGINT UNSIGNED NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_pmp),
  UNIQUE KEY ux_pmp_codigo (codigo),
  KEY ix_pmp_estado_inicio (estado,fecha_inicio_planificada),
  CONSTRAINT fk_pmp_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_pmp_fechas CHECK (fecha_objetivo IS NULL OR fecha_objetivo >= fecha_inicio_planificada)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS orden_produccion (
  id_op BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pmp BIGINT UNSIGNED NOT NULL,
  id_producto BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(60) NOT NULL,
  secuencia_pmp INT UNSIGNED NOT NULL,
  prioridad ENUM('BAJA','NORMAL','ALTA','URGENTE') NOT NULL DEFAULT 'NORMAL',
  estado ENUM('PROGRAMADA','EN_PROCESO','COMPLETADA','CANCELADA') NOT NULL DEFAULT 'PROGRAMADA',
  creado_por BIGINT UNSIGNED NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_op),
  UNIQUE KEY ux_op_codigo (codigo),
  UNIQUE KEY ux_op_pmp_secuencia (id_pmp,secuencia_pmp),
  KEY ix_op_pmp_producto (id_pmp,id_producto),
  KEY ix_op_producto_estado (id_producto,estado),
  CONSTRAINT fk_op_pmp FOREIGN KEY (id_pmp)
    REFERENCES orden_maestra_produccion(id_pmp) ON DELETE RESTRICT,
  CONSTRAINT fk_op_producto FOREIGN KEY (id_producto)
    REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_op_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS orden_produccion_modelo (
  id_op_modelo BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  destino ENUM('PEDIDO','STOCK') NOT NULL,
  fase_objetivo_stock ENUM('HABILITADO','PINTADO','ENSAMBLADO') NULL,
  cantidad_programada DECIMAL(19,4) NOT NULL,
  PRIMARY KEY (id_op_modelo),
  UNIQUE KEY ux_op_modelo_id_op (id_op_modelo,id_op),
  KEY ix_op_modelo_op (id_op),
  KEY ix_op_modelo_modelo (id_modelo),
  CONSTRAINT fk_op_modelo_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_op_modelo_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT ck_op_modelo_destino CHECK (
    cantidad_programada > 0 AND
    ((destino='PEDIDO' AND fase_objetivo_stock IS NULL) OR
     (destino='STOCK' AND fase_objetivo_stock IS NOT NULL))
  )
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS lote_produccion (
  id_lote BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_op_modelo BIGINT UNSIGNED NULL,
  codigo_lote VARCHAR(80) NOT NULL,
  secuencia INT UNSIGNED NOT NULL,
  cantidad_programada DECIMAL(19,4) NOT NULL,
  estado ENUM('PROGRAMADO','EN_PROCESO','COMPLETADO','CANCELADO') NOT NULL DEFAULT 'PROGRAMADO',
  observacion VARCHAR(500) NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_lote),
  UNIQUE KEY ux_lote_codigo (codigo_lote),
  UNIQUE KEY ux_lote_op_secuencia (id_op,secuencia),
  UNIQUE KEY ux_lote_id_op (id_lote,id_op),
  KEY ix_lote_op_modelo (id_op_modelo,id_op),
  KEY ix_lote_op_estado (id_op,estado),
  CONSTRAINT fk_lote_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_lote_op_modelo FOREIGN KEY (id_op_modelo,id_op)
    REFERENCES orden_produccion_modelo(id_op_modelo,id_op) ON DELETE RESTRICT,
  CONSTRAINT ck_lote_cantidad CHECK (cantidad_programada > 0)
) ENGINE=InnoDB;

-- 6. Inventario de producción y registro de avances/movimientos -------------
CREATE TABLE IF NOT EXISTS inv_produccion (
  id_inv_produccion BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NOT NULL,
  fase ENUM('HABILITADO','PINTADO','ENSAMBLADO') NOT NULL,
  clasificacion ENUM('PENDIENTE_PEDIDO','STOCK') NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL DEFAULT 0.0000,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inv_produccion),
  UNIQUE KEY ux_invprod_saldo (id_op,id_modelo,id_lote,fase,clasificacion),
  KEY ix_invprod_fase_clase (fase,clasificacion),
  KEY ix_invprod_modelo (id_modelo),
  CONSTRAINT fk_invprod_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_lote FOREIGN KEY (id_lote,id_op)
    REFERENCES lote_produccion(id_lote,id_op) ON DELETE RESTRICT,
  CONSTRAINT ck_invprod_cantidad CHECK (cantidad >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registro_inv_produccion (
  id_movimiento BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_op_modelo BIGINT UNSIGNED NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NOT NULL,
  id_detalle_pedido BIGINT UNSIGNED NULL,
  tipo ENUM('AVANCE_AREA','ENTRADA_FASE','TRASLADO_FASE','DESPACHO') NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO') NOT NULL,
  fase_origen ENUM('HABILITADO','PINTADO','ENSAMBLADO') NULL,
  fase_destino ENUM('HABILITADO','PINTADO','ENSAMBLADO') NULL,
  clasificacion ENUM('PENDIENTE_PEDIDO','STOCK') NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  horas_reales DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  clave_idempotencia VARCHAR(120) NOT NULL,
  es_prueba TINYINT NOT NULL DEFAULT 0,
  observacion VARCHAR(1000) NULL,
  registrado_por BIGINT UNSIGNED NULL,
  registrado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_movimiento),
  UNIQUE KEY ux_reg_inv_prod_idempotencia (clave_idempotencia),
  KEY ix_reg_inv_prod_op_fecha (id_op,registrado_en),
  KEY ix_reg_inv_prod_op_modelo_area (id_op_modelo,area,tipo),
  KEY ix_reg_inv_prod_modelo_area (id_modelo,area,registrado_en),
  KEY ix_reg_inv_prod_detalle (id_detalle_pedido),
  CONSTRAINT fk_reg_inv_prod_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_prod_op_modelo FOREIGN KEY (id_op_modelo)
    REFERENCES orden_produccion_modelo(id_op_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_prod_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_prod_lote FOREIGN KEY (id_lote,id_op)
    REFERENCES lote_produccion(id_lote,id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_prod_pedido_detalle FOREIGN KEY (id_detalle_pedido)
    REFERENCES pedido_detalle(id_detalle_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_prod_usuario FOREIGN KEY (registrado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_reg_inv_prod_valores CHECK (cantidad > 0 AND horas_reales >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registro_inv (
  id_registro_inv BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_inventario BIGINT UNSIGNED NOT NULL,
  id_compra BIGINT UNSIGNED NULL,
  id_movimiento_produccion BIGINT UNSIGNED NULL,
  id_producto_detalle BIGINT UNSIGNED NULL,
  tipo ENUM('ENTRADA_COMPRA','SALIDA_PRODUCCION','SALIDA_CONSUMIBLE','AJUSTE_ENTRADA','AJUSTE_SALIDA','DEVOLUCION') NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  stock_resultante DECIMAL(19,4) NOT NULL,
  clave_idempotencia VARCHAR(120) NOT NULL,
  referencia VARCHAR(120) NULL,
  observacion VARCHAR(1000) NULL,
  registrado_por BIGINT UNSIGNED NULL,
  registrado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_registro_inv),
  UNIQUE KEY ux_reg_inv_idempotencia (clave_idempotencia),
  KEY ix_reg_inv_item_fecha (id_inventario,registrado_en),
  KEY ix_reg_inv_compra (id_compra),
  KEY ix_reg_inv_mov_prod (id_movimiento_produccion),
  KEY ix_reg_inv_bom (id_producto_detalle),
  CONSTRAINT fk_reg_inv_item FOREIGN KEY (id_inventario)
    REFERENCES inventario(id_inventario) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_compra FOREIGN KEY (id_compra)
    REFERENCES compras(id_compra) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_mov_prod FOREIGN KEY (id_movimiento_produccion)
    REFERENCES registro_inv_produccion(id_movimiento) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_bom FOREIGN KEY (id_producto_detalle)
    REFERENCES producto_detalle(id_producto_detalle) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_inv_usuario FOREIGN KEY (registrado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_reg_inv_valores CHECK (cantidad > 0 AND stock_resultante >= 0)
) ENGINE=InnoDB;

-- 7. Órdenes de entrega -----------------------------------------------------
CREATE TABLE IF NOT EXISTS orden_entrega (
  id_orden_entrega BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pedido BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  estado ENUM('BORRADOR','EMITIDA','ENTREGADA','ANULADA') NOT NULL DEFAULT 'BORRADOR',
  direccion_entrega VARCHAR(500) NULL,
  observacion VARCHAR(1000) NULL,
  creado_por BIGINT UNSIGNED NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_orden_entrega),
  UNIQUE KEY ux_orden_entrega_codigo (codigo),
  KEY ix_orden_entrega_pedido_fecha (id_pedido,fecha),
  CONSTRAINT fk_orden_entrega_pedido FOREIGN KEY (id_pedido)
    REFERENCES pedido(id_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_orden_entrega_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS detalle_orden_entrega (
  id_detalle_entrega BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_orden_entrega BIGINT UNSIGNED NOT NULL,
  id_movimiento_despacho BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  observacion VARCHAR(500) NULL,
  PRIMARY KEY (id_detalle_entrega),
  UNIQUE KEY ux_entrega_movimiento (id_orden_entrega,id_movimiento_despacho),
  KEY ix_detalle_entrega_movimiento (id_movimiento_despacho),
  CONSTRAINT fk_detalle_entrega_orden FOREIGN KEY (id_orden_entrega)
    REFERENCES orden_entrega(id_orden_entrega) ON DELETE RESTRICT,
  CONSTRAINT fk_detalle_entrega_despacho FOREIGN KEY (id_movimiento_despacho)
    REFERENCES registro_inv_produccion(id_movimiento) ON DELETE RESTRICT,
  CONSTRAINT ck_detalle_entrega_cantidad CHECK (cantidad > 0)
) ENGINE=InnoDB;

-- Fin del esquema. Toda la lógica de rutas, consumos, saldos, secuencias,
-- límites de inventario y cálculo de cantidades atendidas vive en Java.
-- Las fechas y horas de registro se generan en MySQL mediante DEFAULT CURRENT_TIMESTAMP.
