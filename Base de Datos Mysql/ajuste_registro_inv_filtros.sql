-- Mejora opcional para filtrar y ordenar el historial global por fecha.
-- Ejecutar una sola vez en la base hrg_construmet_v3.
-- Si ya existe ix_reginv_fecha_id, no vuelvas a ejecutar este archivo.

CREATE INDEX ix_reginv_fecha_id
    ON registro_inv (fecha_movimiento, id_registro_inv);
