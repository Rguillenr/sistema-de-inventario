-- Opcional: quita el ancho de visualización de las columnas booleanas
-- creadas inicialmente como TINYINT(1). No cambia sus valores.
-- Ejecutar solo si ya se ejecutó una versión del esquema con TINYINT(1).

USE hrgconstrumet;

ALTER TABLE cliente MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE proveedor MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE trabajador MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE usuario MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE producto MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE producto_modelo MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE inventario MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE producto_detalle MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE tiempo_producto MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE pedido MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE pedido_detalle MODIFY COLUMN activo TINYINT NOT NULL DEFAULT 1;
ALTER TABLE registro_inv_produccion MODIFY COLUMN es_prueba TINYINT NOT NULL DEFAULT 0;
