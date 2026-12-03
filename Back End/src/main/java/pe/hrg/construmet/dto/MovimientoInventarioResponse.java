package pe.hrg.construmet.dto;
import pe.hrg.construmet.modelo.MovimientoInventario;
import pe.hrg.construmet.modelo.TipoMovimientoInventario;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimientoInventarioResponse(
        Long id,
        Long idInventario,
        LocalDateTime fechaMovimiento,
        TipoMovimientoInventario tipo,
        BigDecimal cantidadSolicitada,
        BigDecimal cantidadAplicada,
        BigDecimal stockResultante,
        Long idTrabajador,
        String referencia,
        String estado,
        String observacion) {

    public static MovimientoInventarioResponse desde(MovimientoInventario movimiento) {
        return new MovimientoInventarioResponse(movimiento.id(), movimiento.idInventario(),
                movimiento.fechaMovimiento(), movimiento.tipo(), movimiento.cantidadSolicitada(),
                movimiento.cantidadAplicada(), movimiento.stockResultante(), movimiento.idTrabajador(), movimiento.referencia(),
                movimiento.estado(), movimiento.observacion());
    }
}
