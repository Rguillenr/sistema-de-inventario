package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.time.LocalDate;

@Entity
@Table(name = "orden_compra")
public class OrdenCompraEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden_compra")
    private Long id;
    @Column(name = "id_pedido")
    private Long idPedido;
    @Column(name = "id_proveedor", nullable = false)
    private Long idProveedor;
    @Column(name = "codigo", nullable = false, length = 50)
    private String codigo;
    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;
    @Column(name = "estado", nullable = false, length = 25)
    private String estado;
    @Column(name = "observacion", length = 500)
    private String observacion;
    @Column(name = "activo", nullable = false)
    private boolean activo;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public OrdenCompraEntidad() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getIdPedido() {
        return idPedido;
    }

    public void setIdPedido(Long idPedido) {
        this.idPedido = idPedido;
    }

    public Long getIdProveedor() {
        return idProveedor;
    }

    public void setIdProveedor(Long idProveedor) {
        this.idProveedor = idProveedor;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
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
