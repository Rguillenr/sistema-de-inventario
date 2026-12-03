package pe.hrg.construmet.servicio;
import pe.hrg.construmet.modelo.MovimientoInventario;


/**
 * Indica si la solicitud creó un movimiento o devolvió uno ya aplicado.
 */
public record MovimientoRegistrado(MovimientoInventario movimiento, boolean repetido) {
}
