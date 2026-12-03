package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "producto_detalle")
public class ProductoDetalleEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pd")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private ProductoEntidad producto;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_inventario", nullable = false)
    private InventarioEntidad inventario;
    @Column(name = "Cantidad_Usada", nullable = false, precision = 19, scale = 4)
    private BigDecimal cantidadUsada;
    @Column(name = "Dimension", length = 100)
    private String dimension;
    @Column(name = "m2", length = 50)
    private String metrosCuadrados;
    @Column(name = "MtLineal", length = 50)
    private String metrosLineales;
    @Column(name = "M2Plancha", length = 50)
    private String metrosPlancha;
    @Column(name = "UNDXMAT", nullable = false, precision = 19, scale = 4)
    private BigDecimal unidadesPorMaterial;
    @Column(name = "Cost_Unidad", nullable = false, precision = 38, scale = 4)
    private BigDecimal costoUnidad;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ProductoDetalleEntidad() {
    }

    public static ProductoDetalleEntidad crear(ProductoEntidad producto, InventarioEntidad inventario, BigDecimal cantidadUsada,
                                               String dimension, String metrosCuadrados, String metrosLineales, String metrosPlancha,
                                               BigDecimal unidadesPorMaterial, BigDecimal costoUnidad) {
        var entidad = new ProductoDetalleEntidad();
        entidad.producto = producto;
        entidad.inventario = inventario;
        entidad.cantidadUsada = cantidadUsada;
        entidad.dimension = dimension;
        entidad.metrosCuadrados = metrosCuadrados;
        entidad.metrosLineales = metrosLineales;
        entidad.metrosPlancha = metrosPlancha;
        entidad.unidadesPorMaterial = unidadesPorMaterial;
        entidad.costoUnidad = costoUnidad;
        return entidad;
    }

    public Long getId() {
        return id;
    }

    public InventarioEntidad getInventario() {
        return inventario;
    }

    public BigDecimal getCantidadUsada() {
        return cantidadUsada;
    }

    public String getDimension() {
        return dimension;
    }

    public String getMetrosCuadrados() {
        return metrosCuadrados;
    }

    public String getMetrosLineales() {
        return metrosLineales;
    }

    public String getMetrosPlancha() {
        return metrosPlancha;
    }

    public BigDecimal getUnidadesPorMaterial() {
        return unidadesPorMaterial;
    }

    public BigDecimal getCostoUnidad() {
        return costoUnidad;
    }

    public boolean isActivo() {
        return activo;
    }

    public void desactivar() {
        this.activo = false;
    }
}
