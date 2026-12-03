package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "pedido")
public class PedidoEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido")
    private Long id;
    @Column(name = "codigo_pedido", nullable = false, length = 50)
    private String codigo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    private ClienteEntidad cliente;
    @Column(name = "fecha_emision", nullable = false)
    private LocalDate fechaEmision;
    @Column(name = "fecha_requerimiento")
    private LocalDate fechaRequerimiento;
    @Column(name = "estado", nullable = false, length = 25)
    private String estado = "REGISTRADO";
    @Column(name = "observacion", length = 500)
    private String observacion;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;
    @OneToMany(mappedBy = "pedido", fetch = FetchType.LAZY)
    private List<PedidoDetalleEntidad> detalles = new ArrayList<>();

    protected PedidoEntidad() {
    }

    public static PedidoEntidad crear(String codigo, ClienteEntidad cliente, LocalDate fechaEmision, LocalDate fechaRequerimiento, String observacion) {
        var x = new PedidoEntidad();
        x.codigo = codigo;
        x.cliente = cliente;
        x.fechaEmision = fechaEmision;
        x.fechaRequerimiento = fechaRequerimiento;
        x.observacion = observacion;
        return x;
    }

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public ClienteEntidad getCliente() {
        return cliente;
    }

    public LocalDate getFechaEmision() {
        return fechaEmision;
    }

    public LocalDate getFechaRequerimiento() {
        return fechaRequerimiento;
    }

    public String getEstado() {
        return estado;
    }

    public String getObservacion() {
        return observacion;
    }

    public boolean isActivo() {
        return activo;
    }

    public List<PedidoDetalleEntidad> getDetalles() {
        return detalles;
    }

    public void actualizar(String codigo, ClienteEntidad cliente, LocalDate fechaEmision,
                           LocalDate fechaRequerimiento, String observacion) {
        this.codigo = codigo;
        this.cliente = cliente;
        this.fechaEmision = fechaEmision;
        this.fechaRequerimiento = fechaRequerimiento;
        this.observacion = observacion;
    }

    public void desactivar() { this.activo = false; }
}
