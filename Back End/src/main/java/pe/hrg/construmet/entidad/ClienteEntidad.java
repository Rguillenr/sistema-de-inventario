package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

@Entity
@Table(name = "cliente")
public class ClienteEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cliente")
    private Long id;
    @Column(name = "cod_cliente", nullable = false, length = 50)
    private String codigo;
    @Column(name = "razon_social", nullable = false, length = 255)
    private String razonSocial;
    @Column(name = "ruc", nullable = false, length = 20)
    private String ruc;
    @Column(name = "correo", length = 150)
    private String correo;
    @Column(name = "telefono", length = 30)
    private String telefono;
    @Column(name = "direccion", length = 255)
    private String direccion;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ClienteEntidad() {
    }

    public static ClienteEntidad crear(String codigo, String razonSocial, String ruc, String correo, String telefono, String direccion) {
        var entidad = new ClienteEntidad();
        entidad.actualizar(codigo, razonSocial, ruc, correo, telefono, direccion);
        return entidad;
    }

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getRazonSocial() {
        return razonSocial;
    }

    public String getRuc() {
        return ruc;
    }

    public String getCorreo() {
        return correo;
    }

    public String getTelefono() {
        return telefono;
    }

    public String getDireccion() {
        return direccion;
    }

    public boolean isActivo() {
        return activo;
    }

    public void actualizar(String codigo, String razonSocial, String ruc, String correo, String telefono, String direccion) {
        this.codigo = codigo;
        this.razonSocial = razonSocial;
        this.ruc = ruc;
        this.correo = correo;
        this.telefono = telefono;
        this.direccion = direccion;
    }

    public void desactivar() {
        this.activo = false;
    }
}
