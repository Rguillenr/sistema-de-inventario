package pe.hrg.construmet.modelo;

/**
 * Movimientos habilitados para el ajuste manual del inventario.
 */
public enum TipoAjusteInventario {
    AJUSTE_ENTRADA,
    AJUSTE_SALIDA,
    DEVOLUCION;

    public TipoMovimientoInventario comoMovimiento() {
        return TipoMovimientoInventario.valueOf(name());
    }
}
