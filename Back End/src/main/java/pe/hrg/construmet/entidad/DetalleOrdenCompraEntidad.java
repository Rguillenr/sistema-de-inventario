package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "detalle_orden_compra")
public class DetalleOrdenCompraEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_oc")
    private Long id;
    @Column(name = "id_orden_compra", nullable = false)
    private Long idOrdenCompra;
    @Column(name = "id_inventario")
    private Long idInventario;
    @Column(name = "cantidad_solicitada", nullable = false, precision = 19, scale = 4)
    private BigDecimal cantidadSolicitada;
    @Column(name = "precio_unitario_estimado", nullable = false, precision = 19, scale = 6)
    private BigDecimal precioUnitarioEstimado;
    @Column(name = "observacion", length = 250)
    private String observacion;

    public DetalleOrdenCompraEntidad() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getIdOrdenCompra() {
        return idOrdenCompra;
    }

    public void setIdOrdenCompra(Long idOrdenCompra) {
        this.idOrdenCompra = idOrdenCompra;
    }

    public Long getIdInventario() {
        return idInventario;
    }

    public void setIdInventario(Long idInventario) {
        this.idInventario = idInventario;
    }

    public BigDecimal getCantidadSolicitada() {
        return cantidadSolicitada;
    }

    public void setCantidadSolicitada(BigDecimal cantidadSolicitada) {
        this.cantidadSolicitada = cantidadSolicitada;
    }

    public BigDecimal getPrecioUnitarioEstimado() {
        return precioUnitarioEstimado;
    }

    public void setPrecioUnitarioEstimado(BigDecimal precioUnitarioEstimado) {
        this.precioUnitarioEstimado = precioUnitarioEstimado;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }
}
