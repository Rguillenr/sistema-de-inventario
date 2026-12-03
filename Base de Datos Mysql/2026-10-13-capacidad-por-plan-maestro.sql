USE hrg_construmet_v3;

CREATE TABLE IF NOT EXISTS capacidad_plan_maestro (
    id_orden_maestra BIGINT UNSIGNED NOT NULL,
    etapa VARCHAR(20) NOT NULL,
    trabajadores_disponibles INT UNSIGNED NOT NULL DEFAULT 0,
    horas_semana DECIMAL(8,2) NOT NULL DEFAULT 48.00,
    configurada BOOLEAN NOT NULL DEFAULT FALSE,
    actualizado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id_orden_maestra, etapa),
    CONSTRAINT fk_capacidad_plan_maestro_omp
        FOREIGN KEY (id_orden_maestra)
        REFERENCES orden_maestra_produccion (id_orden_maestra)
        ON DELETE CASCADE,
    CONSTRAINT ck_capacidad_plan_maestro_etapa
        CHECK (etapa IN ('HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')),
    CONSTRAINT ck_capacidad_plan_maestro_horas
        CHECK (horas_semana > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Upgrade idempotente para instalaciones donde la tabla se creo antes de
-- agregar la marca que distingue el valor inicial del valor editado.
SET @hrg_necesita_marca_capacidad := (
    SELECT COUNT(*) = 0
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'capacidad_plan_maestro'
      AND column_name = 'configurada'
);
SET @hrg_sql_marca_capacidad := IF(
    @hrg_necesita_marca_capacidad,
    'ALTER TABLE capacidad_plan_maestro ADD COLUMN configurada BOOLEAN NOT NULL DEFAULT FALSE AFTER horas_semana',
    'SELECT ''capacidad_plan_maestro.configurada ya existe'' AS resultado'
);
PREPARE hrg_stmt FROM @hrg_sql_marca_capacidad;
EXECUTE hrg_stmt;
DEALLOCATE PREPARE hrg_stmt;

-- Migra la dotacion que ya existia por OP: toma como base la primera OP
-- de cada plan y etapa; las capacidades ya guardadas en esta tabla se conservan.
INSERT IGNORE INTO capacidad_plan_maestro
    (id_orden_maestra, etapa, trabajadores_disponibles, horas_semana)
SELECT id_orden_maestra,
       etapa,
       GREATEST(COALESCE(trabajadores_planeados, 0), 0),
       CASE WHEN COALESCE(horas_semana_disponibles, 0) > 0 THEN horas_semana_disponibles ELSE 48.00 END
FROM (
    SELECT o.id_orden_maestra,
           tp.etapa,
           tp.trabajadores_planeados,
           tp.horas_semana_disponibles,
           ROW_NUMBER() OVER (
               PARTITION BY o.id_orden_maestra, tp.etapa
               ORDER BY o.secuencia_plan, o.id_orden
           ) AS posicion
    FROM orden_produccion_tiempo_plan tp
    JOIN orden_produccion o ON o.id_orden = tp.id_orden
    WHERE o.id_orden_maestra IS NOT NULL
      AND o.activo = TRUE
) capacidad_inicial
WHERE posicion = 1;

SELECT id_orden_maestra, etapa, trabajadores_disponibles, horas_semana
FROM capacidad_plan_maestro
ORDER BY id_orden_maestra,
         FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO');
