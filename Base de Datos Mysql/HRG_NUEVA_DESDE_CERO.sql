-- ============================================================
-- HRG Construmet - esquema nuevo desde cero
-- MySQL 8.0+ / probado conceptualmente para MySQL 8.4
--
-- IMPORTANTE:
-- 1) Este archivo CREA una base nueva llamada hrg_construmet_nueva.
--    Cambia ese nombre antes de ejecutarlo si quieres otro.
-- 2) No lo ejecutes en hrg_construmet_v3: el esquema no es compatible
--    con el backend actual hasta adaptar el código y migrar los datos.
-- 3) El script no contiene datos ni credenciales.
--
-- Reglas plasmadas:
-- - SKU identifica producto; codigo_modelo identifica variante absoluta.
-- - producto_detalle es el BOM completo de un modelo y cada fila pertenece
--   a un área de consumo.
-- - pedido_detalle representa un modelo y cantidad; un pedido puede tener
--   varias filas del mismo SKU si son modelos diferentes.
-- - una OP fabrica un solo modelo. OP de stock y OP de pedido se separan
--   para no mezclar destino/cantidad/fase objetivo.
-- - lotes dividen la producción de una OP; no se asignan a pedidos.
-- - cada avance es un evento inmutable; no hay borrado/anulación de avance.
-- - el consumo del BOM se registra por avance y área.
-- - inventario de proceso usa un saldo unificado PH/ET/PT, clasificado como
--   pendiente de pedido o stock, con movimientos auditables.
-- - el despacho guarda el reparto indicado por el usuario a cada pedido.
-- ============================================================

SET NAMES utf8mb4 COLLATE utf8mb4_spanish_ci;

-- ------------------------ Clientes ---------------------------
CREATE TABLE cliente (
  id_cliente BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NULL,
  razon_social VARCHAR(180) NOT NULL,
  ruc VARCHAR(20) NULL,
  contacto VARCHAR(160) NULL,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  direccion VARCHAR(300) NULL,
  PRIMARY KEY (id_cliente),
  UNIQUE KEY ux_cliente_codigo (codigo),
  UNIQUE KEY ux_cliente_ruc (ruc),
  KEY ix_cliente_nombre (razon_social),
  CONSTRAINT ck_cliente_razon CHECK (TRIM(razon_social) <> '')
) ENGINE=InnoDB;

-- ----------------------- Proveedores ------------------------
CREATE TABLE proveedor (
  id_proveedor BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NULL,
  razon_social VARCHAR(180) NOT NULL,
  ruc VARCHAR(20) NULL,
  contacto VARCHAR(160) NULL,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  direccion VARCHAR(300) NULL,
  PRIMARY KEY (id_proveedor),
  UNIQUE KEY ux_proveedor_codigo (codigo),
  UNIQUE KEY ux_proveedor_ruc (ruc),
  KEY ix_proveedor_nombre (razon_social),
  CONSTRAINT ck_proveedor_razon CHECK (TRIM(razon_social) <> '')
) ENGINE=InnoDB;

-- ------------------------ Personal ---------------------------
CREATE TABLE trabajador (
  id_trabajador BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(40) NOT NULL,
  dni VARCHAR(20) NULL,
  nombres VARCHAR(120) NOT NULL,
  apellidos VARCHAR(120) NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO','ADMINISTRACION') NOT NULL,
  estado_laboral ENUM('ACTIVO','INACTIVO','LICENCIA','SUSPENDIDO') NOT NULL DEFAULT 'ACTIVO',
  activo BOOLEAN NOT NULL DEFAULT TRUE,
  telefono VARCHAR(40) NULL,
  correo VARCHAR(180) NULL,
  fecha_ingreso DATE NULL,
  PRIMARY KEY (id_trabajador),
  UNIQUE KEY ux_trabajador_codigo (codigo),
  UNIQUE KEY ux_trabajador_dni (dni),
  KEY ix_trabajador_area_activo (area,activo,estado_laboral),
  CONSTRAINT ck_trabajador_nombre CHECK (TRIM(nombres) <> '' AND TRIM(apellidos) <> '')
) ENGINE=InnoDB;

-- ------------------------- Usuarios -------------------------
CREATE TABLE usuario (
  id_usuario BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_trabajador BIGINT UNSIGNED NULL,
  nombre_usuario VARCHAR(80) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  rol VARCHAR(40) NOT NULL DEFAULT 'USUARIO',
  PRIMARY KEY (id_usuario),
  UNIQUE KEY ux_usuario_nombre (nombre_usuario),
  UNIQUE KEY ux_usuario_trabajador (id_trabajador),
  CONSTRAINT fk_usuario_trabajador FOREIGN KEY (id_trabajador)
    REFERENCES trabajador(id_trabajador) ON DELETE RESTRICT,
  CONSTRAINT ck_usuario_password CHECK (CHAR_LENGTH(password_hash) >= 20)
) ENGINE=InnoDB;

-- ---------------- Inventario de materiales ------------------
CREATE TABLE inventario (
  id_inventario BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(60) NOT NULL,
  nombre VARCHAR(200) NOT NULL,
  tipo_inventario ENUM('ALMACEN','MATERIA_PRIMA','PINTURA','ENSAMBLAJE') NOT NULL,
  familia VARCHAR(100) NULL,
  categoria VARCHAR(100) NULL,
  subcategoria VARCHAR(100) NULL,
  especificaciones VARCHAR(1000) NULL,
  unidad VARCHAR(30) NOT NULL,
  stock_actual DECIMAL(19,4) NOT NULL DEFAULT 0,
  stock_minimo DECIMAL(19,4) NOT NULL DEFAULT 0,
  costo_unitario DECIMAL(19,6) NOT NULL DEFAULT 0,
  PRIMARY KEY (id_inventario),
  UNIQUE KEY ux_inventario_codigo (codigo),
  KEY ix_inventario_tipo_activo (tipo_inventario,activo),
  KEY ix_inventario_nombre (nombre),
  KEY ix_inventario_categoria (familia,categoria,subcategoria),
  CONSTRAINT ck_inventario_saldos CHECK (stock_actual >= 0 AND stock_minimo >= 0 AND costo_unitario >= 0),
  CONSTRAINT ck_inventario_nombre CHECK (TRIM(nombre) <> '' AND TRIM(unidad) <> '')
) ENGINE=InnoDB;

-- ------------------------- Productos ------------------------
CREATE TABLE producto (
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
  activo TINYINT(1) NOT NULL DEFAULT 1,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_producto),
  UNIQUE KEY ux_producto_sku (sku),
  KEY ix_producto_nombre (nombre),
  KEY ix_producto_rubro_activo (rubro,activo),
  CONSTRAINT ck_producto_texto CHECK (TRIM(sku) <> '' AND TRIM(nombre) <> '')
) ENGINE=InnoDB;

-- Modelo absoluto: la composición/ruta pertenece a este código, no al SKU.
CREATE TABLE producto_modelo (
  id_modelo BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_producto BIGINT UNSIGNED NOT NULL,
  codigo_modelo VARCHAR(80) NOT NULL,
  nombre VARCHAR(200) NOT NULL,
  descripcion VARCHAR(1000) NULL,
  activo BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id_modelo),
  UNIQUE KEY ux_modelo_producto_par (id_producto,id_modelo),
  UNIQUE KEY ux_modelo_codigo_global (codigo_modelo),
  KEY ix_modelo_codigo (codigo_modelo),
  KEY ix_modelo_producto_activo (id_producto,activo),
  CONSTRAINT fk_modelo_producto FOREIGN KEY (id_producto)
    REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT ck_modelo_texto CHECK (TRIM(codigo_modelo) <> '' AND TRIM(nombre) <> '')
) ENGINE=InnoDB;

-- BOM por modelo. La presencia de una fila en un área habilita esa etapa
-- para el modelo; no se guardan filas de DESPACHO en esta tabla.
CREATE TABLE producto_detalle (
  id_producto_detalle BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_modelo BIGINT UNSIGNED NOT NULL,
  id_inventario BIGINT UNSIGNED NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') NOT NULL,
  cantidad_por_unidad DECIMAL(19,4) NOT NULL,
  dimension VARCHAR(150) NULL,

  PRIMARY KEY (id_producto_detalle),
  KEY ix_pd_modelo_area (id_modelo,area,activo),
  KEY ix_pd_inventario (id_inventario),
  CONSTRAINT fk_pd_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_pd_inventario FOREIGN KEY (id_inventario)
    REFERENCES inventario(id_inventario) ON DELETE RESTRICT,
  CONSTRAINT ck_pd_cantidad CHECK (cantidad_por_unidad > 0)
) ENGINE=InnoDB;

-- Horas-hombre estándar por modelo/área; Despacho se incluye para pedidos.

-- ------------------------ Pedidos ---------------------------
CREATE TABLE pedido (
  id_pedido BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_cliente BIGINT UNSIGNED NOT NULL,
  codigo_pedido VARCHAR(60) NOT NULL,
  fecha_emision DATE NOT NULL,
  fecha_requerimiento DATE NULL,
  estado ENUM('REGISTRADO','EN_PRODUCCION','COMPLETADA','CANCELADO') NOT NULL DEFAULT 'REGISTRADO',
  observacion VARCHAR(1000) NULL,
  PRIMARY KEY (id_pedido),
  UNIQUE KEY ux_pedido_codigo (codigo_pedido),
  KEY ix_pedido_cliente_fecha (id_cliente,fecha_emision),
  KEY ix_pedido_estado_fecha (estado,fecha_emision),
  CONSTRAINT fk_pedido_cliente FOREIGN KEY (id_cliente)
    REFERENCES cliente(id_cliente) ON DELETE RESTRICT,
  CONSTRAINT ck_pedido_fechas CHECK (fecha_requerimiento IS NULL OR fecha_requerimiento >= fecha_emision)
) ENGINE=InnoDB;

-- Una fila por modelo solicitado. Atendido se calcula desde los despachos
-- para evitar mantener dos fuentes de verdad de cantidades despachadas.
CREATE TABLE pedido_detalle (
  id_detalle_pedido BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pedido BIGINT UNSIGNED NOT NULL,
  id_producto BIGINT UNSIGNED NOT NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  precio_unitario DECIMAL(19,6) NULL,
  observacion VARCHAR(500) NULL,
  PRIMARY KEY (id_detalle_pedido),
  KEY ix_pedido_detalle_pedido (id_pedido),
  KEY ix_pedido_detalle_modelo (id_modelo),
  CONSTRAINT fk_pedido_detalle_pedido FOREIGN KEY (id_pedido)
    REFERENCES pedido(id_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_pedido_detalle_producto FOREIGN KEY (id_producto)
    REFERENCES producto(id_producto) ON DELETE RESTRICT,
  CONSTRAINT fk_pedido_detalle_modelo_producto FOREIGN KEY (id_producto,id_modelo)
    REFERENCES producto_modelo(id_producto,id_modelo) ON DELETE RESTRICT,
  CONSTRAINT ck_pedido_detalle_valores CHECK (cantidad > 0 AND (precio_unitario IS NULL OR precio_unitario >= 0))
) ENGINE=InnoDB;

-- ------------------------- Compras --------------------------
CREATE TABLE orden_compra (
  id_orden_compra BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_proveedor BIGINT UNSIGNED NOT NULL,
  id_pedido BIGINT UNSIGNED NULL COMMENT 'NULL si es reposición general de inventario',
  codigo VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  estado ENUM('BORRADOR','ENVIADA','PARCIAL','RECIBIDA','CANCELADA') NOT NULL DEFAULT 'BORRADOR',
  observacion VARCHAR(1000) NULL,
  PRIMARY KEY (id_orden_compra),
  UNIQUE KEY ux_orden_compra_codigo (codigo),
  KEY ix_oc_proveedor_fecha (id_proveedor,fecha),
  KEY ix_oc_pedido (id_pedido),
  CONSTRAINT fk_oc_proveedor FOREIGN KEY (id_proveedor)
    REFERENCES proveedor(id_proveedor) ON DELETE RESTRICT,
  CONSTRAINT fk_oc_pedido FOREIGN KEY (id_pedido)
    REFERENCES pedido(id_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_oc_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE detalle_orden_compra (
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

-- Una fila por recepción real: soporta entregas parciales de una misma OC.
CREATE TABLE compra_recepcion (
  id_recepcion BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_detalle_oc BIGINT UNSIGNED NOT NULL,
  fecha_recepcion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  numero_documento VARCHAR(100) NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  cantidad_recibida DECIMAL(19,4) NOT NULL,
  costo_unitario_real DECIMAL(19,6) NOT NULL,
  observacion VARCHAR(500) NULL,
  recibido_por BIGINT UNSIGNED NULL,
  PRIMARY KEY (id_recepcion),
  UNIQUE KEY ux_recepcion_idempotencia (clave_idempotencia),
  KEY ix_recepcion_detalle_fecha (id_detalle_oc,fecha_recepcion),
  CONSTRAINT fk_recepcion_detalle_oc FOREIGN KEY (id_detalle_oc)
    REFERENCES detalle_orden_compra(id_detalle_oc) ON DELETE RESTRICT,
  CONSTRAINT fk_recepcion_usuario FOREIGN KEY (recibido_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_recepcion_valores CHECK (cantidad_recibida > 0 AND costo_unitario_real >= 0)
) ENGINE=InnoDB;

-- ----------------------- PMP y capacidad --------------------
CREATE TABLE orden_maestra_produccion (
  id_pmp BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  codigo VARCHAR(60) NOT NULL,
  descripcion VARCHAR(200) NULL,
  prioridad ENUM('BAJA','NORMAL','ALTA','URGENTE') NOT NULL DEFAULT 'NORMAL',
  fecha_inicio_planificada DATE NOT NULL,
  fecha_objetivo DATE NULL,
  estado ENUM('PROGRAMADA','EN_PROCESO','COMPLETADA','CANCELADA') NOT NULL DEFAULT 'PROGRAMADA',
  observacion VARCHAR(1000) NULL,
  PRIMARY KEY (id_pmp),
  UNIQUE KEY ux_pmp_codigo (codigo),
  KEY ix_pmp_estado_inicio (estado,fecha_inicio_planificada),
  CONSTRAINT fk_pmp_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_pmp_fechas CHECK (fecha_objetivo IS NULL OR fecha_objetivo >= fecha_inicio_planificada)
) ENGINE=InnoDB;


-- ------------------- OP, asignaciones y lotes ---------------
-- Para stock se crea otra OP del mismo modelo con destino STOCK y fase objetivo.
-- Esta separación evita que stock para una fase se mezcle con unidades de pedido.
CREATE TABLE orden_produccion (
  id_op BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pmp BIGINT UNSIGNED NOT NULL,
  id_modelo BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(60) NOT NULL,
  secuencia_pmp INT UNSIGNED NOT NULL,
  destino ENUM('PEDIDO','STOCK') NOT NULL,
  fase_objetivo_stock ENUM('HABILITACION','PINTURA','ENSAMBLAJE') NULL,
  cantidad_programada DECIMAL(19,4) NOT NULL,
  prioridad ENUM('BAJA','NORMAL','ALTA','URGENTE') NOT NULL DEFAULT 'NORMAL',
  estado ENUM('PROGRAMADA','EN_PROCESO','COMPLETADA','CANCELADA') NOT NULL DEFAULT 'PROGRAMADA',
  PRIMARY KEY (id_op),
  UNIQUE KEY ux_op_codigo (codigo),
  UNIQUE KEY ux_op_pmp_secuencia (id_pmp,secuencia_pmp),
  KEY ix_op_modelo_estado (id_modelo,estado),
  KEY ix_op_pmp (id_pmp),
  CONSTRAINT fk_op_pmp FOREIGN KEY (id_pmp)
    REFERENCES orden_maestra_produccion(id_pmp) ON DELETE RESTRICT,
  CONSTRAINT fk_op_modelo FOREIGN KEY (id_modelo)
    REFERENCES producto_modelo(id_modelo) ON DELETE RESTRICT,
  CONSTRAINT fk_op_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_op_cantidad CHECK (cantidad_programada > 0),
  CONSTRAINT ck_op_destino_fase CHECK (
    (destino='PEDIDO' AND fase_objetivo_stock IS NULL) OR
    (destino='STOCK' AND fase_objetivo_stock IS NOT NULL)
  )
) ENGINE=InnoDB;

CREATE TABLE asignacion_op_pedido (
  id_asignacion BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_detalle_pedido BIGINT UNSIGNED NOT NULL,
  cantidad_asignada DECIMAL(19,4) NOT NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_asignacion),
  UNIQUE KEY ux_op_pedido_detalle (id_op,id_detalle_pedido),
  KEY ix_asignacion_pedido_detalle (id_detalle_pedido),
  CONSTRAINT fk_asig_op_pedido_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_asig_op_pedido_detalle FOREIGN KEY (id_detalle_pedido)
    REFERENCES pedido_detalle(id_detalle_pedido) ON DELETE RESTRICT,
  CONSTRAINT ck_asig_op_cantidad CHECK (cantidad_asignada > 0)
) ENGINE=InnoDB;

CREATE TABLE lote_produccion (
  id_lote BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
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
  KEY ix_lote_op_estado (id_op,estado),
  CONSTRAINT fk_lote_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT ck_lote_cantidad CHECK (cantidad_programada > 0)
) ENGINE=InnoDB;

-- Evento de avance inmutable. Las áreas válidas se leen del BOM del modelo;
-- DESPACHO solo aplica a una OP de destino PEDIDO.
CREATE TABLE registro_prod_hab (
  id_avance BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NOT NULL,
  area ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO') NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  horas_reales DECIMAL(12,4) NOT NULL DEFAULT 0,
  clave_idempotencia VARCHAR(100) NOT NULL,
  observacion VARCHAR(1000) NULL,
  registrado_por BIGINT UNSIGNED NULL,
  registrado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_avance),
  UNIQUE KEY ux_avance_idempotencia (clave_idempotencia),
  KEY ix_avance_op_area (id_op,area,registrado_en),
  KEY ix_avance_lote_area (id_lote,area),
  CONSTRAINT fk_avance_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_avance_lote_op FOREIGN KEY (id_lote,id_op)
    REFERENCES lote_produccion(id_lote,id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_avance_usuario FOREIGN KEY (registrado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_avance_valores CHECK (cantidad > 0 AND horas_reales >= 0)
) ENGINE=InnoDB;

-- Inventario unificado de producción. area_ultima_completada conserva la
-- posición dentro de PH mientras pasa por habilitación/mecanizado/soldadura.
-- Clasificación STock/PENDIENTE_PEDIDO es independiente de fase.
CREATE TABLE inv_produccion (
  id_inv_produccion BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NOT NULL,
  fase ENUM('PH','ET','PT') NOT NULL,
  area_ultima_completada ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') NOT NULL,
  clasificacion ENUM('PENDIENTE_PEDIDO','STOCK') NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL DEFAULT 0,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_inv_produccion),
  UNIQUE KEY ux_invprod_posicion (id_op,id_lote,fase,area_ultima_completada,clasificacion),
  KEY ix_invprod_fase_clasificacion (fase,clasificacion),
  KEY ix_invprod_op_lote (id_op,id_lote),
  CONSTRAINT fk_invprod_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_lote_op FOREIGN KEY (id_lote,id_op)
    REFERENCES lote_produccion(id_lote,id_op) ON DELETE RESTRICT,
  CONSTRAINT ck_invprod_cantidad CHECK (cantidad >= 0)
) ENGINE=InnoDB;

-- Kardex del producto en proceso: entradas, avances internos, cambios de fase,
-- conversión pendiente->stock y salida por despacho.
CREATE TABLE registro_inv_produccion (
  id_movimiento BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_op BIGINT UNSIGNED NOT NULL,
  id_lote BIGINT UNSIGNED NOT NULL,
  id_avance BIGINT UNSIGNED NULL,
  tipo ENUM('ENTRADA_FASE','TRASPASO_AREA','TRASPASO_FASE','CONVERSION_A_STOCK','DESPACHO') NOT NULL,
  fase_origen ENUM('PH','ET','PT') NULL,
  area_origen ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') NULL,
  clasificacion_origen ENUM('PENDIENTE_PEDIDO','STOCK') NULL,
  fase_destino ENUM('PH','ET','PT') NULL,
  area_destino ENUM('HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') NULL,
  clasificacion_destino ENUM('PENDIENTE_PEDIDO','STOCK') NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  clave_idempotencia VARCHAR(120) NOT NULL,
  observacion VARCHAR(1000) NULL,
  registrado_por BIGINT UNSIGNED NULL,
  registrado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_movimiento),
  UNIQUE KEY ux_invprod_mov_idempotencia (clave_idempotencia),
  KEY ix_invprod_mov_op_fecha (id_op,registrado_en),
  KEY ix_invprod_mov_avance (id_avance),
  CONSTRAINT fk_invprod_mov_op FOREIGN KEY (id_op)
    REFERENCES orden_produccion(id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_mov_lote_op FOREIGN KEY (id_lote,id_op)
    REFERENCES lote_produccion(id_lote,id_op) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_mov_avance FOREIGN KEY (id_avance)
    REFERENCES registro_prod_hab(id_avance) ON DELETE RESTRICT,
  CONSTRAINT fk_invprod_mov_usuario FOREIGN KEY (registrado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_invprod_mov_cantidad CHECK (cantidad > 0)
) ENGINE=InnoDB;

-- Despacho: el operador indica manualmente el reparto del avance entre pedidos.
CREATE TABLE registro_despacho_detalle (
  id_despacho_detalle BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_avance BIGINT UNSIGNED NOT NULL,
  id_detalle_pedido BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  PRIMARY KEY (id_despacho_detalle),
  UNIQUE KEY ux_despacho_avance_detalle (id_avance,id_detalle_pedido),
  KEY ix_despacho_pedido_detalle (id_detalle_pedido),
  CONSTRAINT fk_despacho_avance FOREIGN KEY (id_avance)
    REFERENCES registro_prod_hab(id_avance) ON DELETE RESTRICT,
  CONSTRAINT fk_despacho_pedido_detalle FOREIGN KEY (id_detalle_pedido)
    REFERENCES pedido_detalle(id_detalle_pedido) ON DELETE RESTRICT,
  CONSTRAINT ck_despacho_cantidad CHECK (cantidad > 0)
) ENGINE=InnoDB;

-- Kardex de materiales. El consumo apunta al avance y a la fila concreta del BOM.
CREATE TABLE registro_inv (
  id_registro_inv BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_inventario BIGINT UNSIGNED NOT NULL,
  id_compra_recepcion BIGINT UNSIGNED NULL,
  id_avance BIGINT UNSIGNED NULL,
  id_producto_detalle BIGINT UNSIGNED NULL,
  tipo ENUM('ENTRADA_COMPRA','SALIDA_PRODUCCION','SALIDA_EPP','AJUSTE_ENTRADA','AJUSTE_SALIDA','DEVOLUCION') NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  stock_resultante DECIMAL(19,4) NOT NULL,
  clave_idempotencia VARCHAR(120) NOT NULL,
  referencia VARCHAR(120) NULL,
  observacion VARCHAR(1000) NULL,
  PRIMARY KEY (id_registro_inv),
  UNIQUE KEY ux_registro_inv_idempotencia (clave_idempotencia),
  KEY ix_registro_inv_item_fecha (id_inventario,registrado_en),
  KEY ix_registro_inv_avance (id_avance),
  KEY ix_registro_inv_compra (id_compra_recepcion),
  CONSTRAINT fk_registro_inv_item FOREIGN KEY (id_inventario)
    REFERENCES inventario(id_inventario) ON DELETE RESTRICT,
  CONSTRAINT fk_registro_inv_recepcion FOREIGN KEY (id_compra_recepcion)
    REFERENCES compra_recepcion(id_recepcion) ON DELETE RESTRICT,
  CONSTRAINT fk_registro_inv_avance FOREIGN KEY (id_avance)
    REFERENCES registro_prod_hab(id_avance) ON DELETE RESTRICT,
  CONSTRAINT fk_registro_inv_bom FOREIGN KEY (id_producto_detalle)
    REFERENCES producto_detalle(id_producto_detalle) ON DELETE RESTRICT,
  CONSTRAINT fk_registro_inv_usuario FOREIGN KEY (registrado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL,
  CONSTRAINT ck_registro_inv_cantidad CHECK (cantidad > 0 AND stock_resultante >= 0)
) ENGINE=InnoDB;

-- -------------------- Órdenes de entrega --------------------
-- Documento comercial/logístico opcional; no reemplaza el evento de Despacho.
CREATE TABLE orden_entrega (
  id_orden_entrega BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_pedido BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(60) NOT NULL,
  fecha DATE NOT NULL,
  estado ENUM('BORRADOR','EMITIDA','ENTREGADA','ANULADA') NOT NULL DEFAULT 'BORRADOR',
  direccion_entrega VARCHAR(500) NULL,
  observacion VARCHAR(1000) NULL,
  PRIMARY KEY (id_orden_entrega),
  UNIQUE KEY ux_orden_entrega_codigo (codigo),
  KEY ix_orden_entrega_pedido (id_pedido,fecha),
  CONSTRAINT fk_orden_entrega_pedido FOREIGN KEY (id_pedido)
    REFERENCES pedido(id_pedido) ON DELETE RESTRICT,
  CONSTRAINT fk_orden_entrega_usuario FOREIGN KEY (creado_por)
    REFERENCES usuario(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE detalle_orden_entrega (
  id_detalle_entrega BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_orden_entrega BIGINT UNSIGNED NOT NULL,
  id_despacho_detalle BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(19,4) NOT NULL,
  observacion VARCHAR(500) NULL,
  PRIMARY KEY (id_detalle_entrega),
  UNIQUE KEY ux_entrega_despacho (id_orden_entrega,id_despacho_detalle),
  KEY ix_entrega_despacho (id_despacho_detalle),
  CONSTRAINT fk_detalle_entrega_orden FOREIGN KEY (id_orden_entrega)
    REFERENCES orden_entrega(id_orden_entrega) ON DELETE RESTRICT,
  CONSTRAINT fk_detalle_entrega_despacho FOREIGN KEY (id_despacho_detalle)
    REFERENCES registro_despacho_detalle(id_despacho_detalle) ON DELETE RESTRICT,
  CONSTRAINT ck_detalle_entrega_cantidad CHECK (cantidad > 0)
) ENGINE=InnoDB;

-- La inmutabilidad del modelo desde la primera OP se valida en los servicios del backend, sin triggers.


-- ============================================================
-- Reglas que debe asegurar el backend en transacciones:
-- * todo producto activo tiene al menos un modelo activo;
-- * modelos elegidos en pedido pertenecen al SKU escogido en pantalla;
-- * OP destino PEDIDO solo se asigna a detalles del mismo modelo;
-- * suma de asignaciones OP-pedido <= cantidad pendiente de cada detalle;
-- * destino STOCK no tiene asignaciones a pedido y respeta su fase objetivo;
-- * OP total = cantidad de lotes; el PMP inicia con un lote y permite dividirlo;
-- * el área activa es la siguiente área con BOM del modelo;
-- * el avance no supera unidades habilitadas por áreas anteriores;
-- * consumo = BOM(modelo, área) x avance parcial, con stock suficiente;
-- * ante falta de material se informa máximo producible y se espera confirmación;
-- * crear el avance, consumir BOM, mover inv_produccion y kardex es atómico;
-- * no se borra/revierte un avance; todo evento usa clave idempotente única;
-- * conversión a stock solo reclasifica la cantidad indicada en fase elegida;
-- * despacho requiere reparto explícito cuya suma = cantidad despachada, y
--   ninguna línea supera su saldo pendiente; pedido se completa al completar todo;
-- * una OP stock recorre las áreas aplicables hasta fase_objetivo_stock;
-- * despacho es salida del inventario de producción, nunca entrada a stock final.
-- ============================================================
