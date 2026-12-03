-- Ejecutar una sola vez en hrg_construmet_v3 si la base ya fue creada.
-- Permite auditar en Kardex el producto terminado generado por produccion.
ALTER TABLE registro_inv DROP CHECK ck_reginv_tipo;
ALTER TABLE registro_inv
  ADD CONSTRAINT ck_reginv_tipo CHECK (tipo IN (
    'ENTRADA_COMPRA','ENTRADA_PRODUCCION','SALIDA_PRODUCCION','SALIDA_EPP',
    'AJUSTE_ENTRADA','AJUSTE_SALIDA','DEVOLUCION'
  ));
