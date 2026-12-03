package pe.hrg.construmet.dto;
import pe.hrg.construmet.modelo.RegistroInventario;
import pe.hrg.construmet.modelo.TipoMovimientoInventario;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RegistroInventarioResponse(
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

    public static RegistroInventarioResponse desde(RegistroInventario registro) {
        return new RegistroInventarioResponse(registro.id(), registro.idInventario(), registro.codigoArticulo(),
                registro.nombreArticulo(), registro.unidad(), registro.fechaMovimiento(), registro.tipo(),
                registro.cantidadSolicitada(), registro.cantidadAplicada(), registro.stockResultante(),
                registro.idTrabajador(), registro.nombreTrabajador(), registro.referencia(), registro.estado(),
                registro.observacion(), registro.idOrdenProduccion(), registro.codigoPmp(), registro.codigoPedido());
    }
}
