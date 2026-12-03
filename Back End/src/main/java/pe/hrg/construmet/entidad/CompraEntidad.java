package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "compras")
public class CompraEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_compra")
    private Long id;
    @Column(name = "id_detalle_oc", nullable = false)
    private Long idDetalleOc;
    @Column(name = "id_proveedor", nullable = false)
    private Long idProveedor;
    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;
    @Column(name = "numero_documento", length = 60)
    private String numeroDocumento;
    @Column(name = "clave_idempotencia", length = 80, unique = true)
    private String claveIdempotencia;
    @Column(name = "cantidad", nullable = false, precision = 19, scale = 4)
    private BigDecimal cantidad;
    @Column(name = "precio_unitario", nullable = false, precision = 19, scale = 6)
    private BigDecimal precioUnitario;
    @Column(name = "subtotal", nullable = false, precision = 19, scale = 2)
    private BigDecimal subtotal;
    @Column(name = "observacion", length = 500)
    private String observacion;
    @Column(name = "activo", nullable = false)
    private boolean activo;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public CompraEntidad() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getIdDetalleOc() {
        return idDetalleOc;
    }

    public void setIdDetalleOc(Long idDetalleOc) {
        this.idDetalleOc = idDetalleOc;
    }

    public Long getIdProveedor() {
        return idProveedor;
    }

    public void setIdProveedor(Long idProveedor) {
        this.idProveedor = idProveedor;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public String getNumeroDocumento() {
        return numeroDocumento;
    }

    public void setNumeroDocumento(String numeroDocumento) {
        this.numeroDocumento = numeroDocumento;
    }

    public String getClaveIdempotencia() {
        return claveIdempotencia;
    }

    public void setClaveIdempotencia(String claveIdempotencia) {
        this.claveIdempotencia = claveIdempotencia;
    }

    public BigDecimal getCantidad() {
        return cantidad;
    }

    public void setCantidad(BigDecimal cantidad) {
        this.cantidad = cantidad;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
