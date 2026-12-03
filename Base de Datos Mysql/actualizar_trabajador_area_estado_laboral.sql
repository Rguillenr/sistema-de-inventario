-- Continuacion de la migracion de trabajador.
-- estado_laboral ya existe. Ejecuta este archivo en hrg_construmet_v3.
USE hrg_construmet_v3;

UPDATE trabajador
SET
  area = CASE
    WHEN UPPER(cargo) LIKE '%HABILIT%' THEN 'HABILITACION'
    WHEN UPPER(cargo) LIKE '%MAQUINIST%' OR UPPER(cargo) LIKE '%MECANIZ%' THEN 'MECANIZADO'
    WHEN UPPER(cargo) LIKE '%PLASMA%' THEN 'PLASMA'
    WHEN UPPER(cargo) LIKE '%SOLDAD%' THEN 'SOLDADURA'
    WHEN UPPER(cargo) LIKE '%PINTOR%' OR UPPER(cargo) LIKE '%PINTURA%' THEN 'PINTURA'
    WHEN UPPER(cargo) LIKE '%ENSAMBL%' THEN 'ENSAMBLAJE'
    WHEN UPPER(cargo) LIKE '%ALMAC%' OR UPPER(cargo) LIKE '%LOGIST%' THEN 'ALMACEN'
    WHEN UPPER(cargo) LIKE '%PRACTICANT%' THEN 'PRACTICANTE'
    WHEN UPPER(cargo) LIKE '%EXTERNO%' THEN 'EXTERNO'
    WHEN UPPER(cargo) LIKE '%ADMIN%'
      OR UPPER(cargo) LIKE '%CONTAB%'
      OR UPPER(cargo) LIKE '%JEFE DE PLANTA%' THEN 'ADMINISTRATIVO'
    ELSE NULL
  END,
  estado_laboral = CASE
    WHEN activo = FALSE THEN 'INACTIVO'
    ELSE 'OTROS'
  END
WHERE id_trabajador > 0;

ALTER TABLE trabajador
  ADD CONSTRAINT ck_trabajador_area CHECK (
    area IS NULL OR area IN (
      'HABILITACION', 'MECANIZADO', 'PLASMA', 'SOLDADURA', 'PINTURA',
      'ENSAMBLAJE', 'ADMINISTRATIVO', 'ALMACEN', 'PRACTICANTE', 'EXTERNO'
    )
  ),
  ADD CONSTRAINT ck_trabajador_estado_laboral CHECK (
    estado_laboral IN ('EN PLANILLA', 'EN HONORARIOS', 'EXTERNO', 'OTROS', 'INACTIVO')
  ),
  ADD CONSTRAINT ck_trabajador_estado_activo CHECK (
    (estado_laboral = 'INACTIVO' AND activo = FALSE)
    OR (estado_laboral <> 'INACTIVO' AND activo = TRUE)
  );

SELECT id_trabajador, codigo, cargo, area, estado_laboral, activo
FROM trabajador
ORDER BY id_trabajador;
