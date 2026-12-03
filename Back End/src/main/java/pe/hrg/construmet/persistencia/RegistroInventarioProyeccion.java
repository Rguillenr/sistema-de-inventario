package pe.hrg.construmet.persistencia;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface RegistroInventarioProyeccion {
    Long getId();
    Long getIdInventario();
    String getCodigoArticulo();
    String getNombreArticulo();
    String getUnidad();
    LocalDateTime getFechaMovimiento();
    String getTipo();
    BigDecimal getCantidadSolicitada();
    BigDecimal getCantidadAplicada();
    BigDecimal getStockResultante();
    Long getIdTrabajador();
    String getNombreTrabajador();
    String getReferencia();
    String getEstado();
    String getObservacion();
    Long getIdOrdenProduccion();
    String getCodigoPmp();
    String getCodigoPedido();
}
