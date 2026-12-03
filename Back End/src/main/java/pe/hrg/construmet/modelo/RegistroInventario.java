package pe.hrg.construmet.modelo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RegistroInventario(
        Long id,
        Long idInventario,
        String codigoArticulo,
        String nombreArticulo,
        String unidad,
        LocalDateTime fechaMovimiento,
        TipoMovimientoInventario tipo,
        BigDecimal cantidadSolicitada,
        BigDecimal cantidadAplicada,
        BigDecimal stockResultante,
        Long idTrabajador,
        String nombreTrabajador,
        String referencia,
        String estado,
        String observacion,
        Long idOrdenProduccion,
        String codigoPmp,
        String codigoPedido) {
}
