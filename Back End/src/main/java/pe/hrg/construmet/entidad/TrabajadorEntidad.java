package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.time.LocalDate;

@Entity
@Table(name = "trabajador")
public class TrabajadorEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_trabajador")
    private Long id;
    @Column(name = "codigo", nullable = false, length = 30)
    private String codigo;
    @Column(name = "dni", length = 20)
    private String dni;
    @Column(name = "nombres", nullable = false, length = 120)
    private String nombres;
    @Column(name = "apellidos", nullable = false, length = 120)
    private String apellidos;
    @Transient
    private String cargo;
    @Column(name = "area", length = 80)
    private String area;
    @Column(name = "estado_laboral", nullable = false, length = 30)
    private String estadoLaboral;
    @Column(name = "correo", length = 160)
    private String correo;
    @Column(name = "telefono", length = 30)
    private String telefono;
    @Column(name = "fecha_ingreso")
    private LocalDate fechaIngreso;
    @Column(name = "activo", nullable = false)
    private boolean activo;

    protected TrabajadorEntidad() {
    }

    public static TrabajadorEntidad crear(String codigo, String dni, String nombres, String apellidos, String cargo,
                                         String area, String estadoLaboral, String correo, String telefono,
                                         LocalDate fechaIngreso) {
        var t = new TrabajadorEntidad();
        t.actualizar(codigo, dni, nombres, apellidos, cargo, area, estadoLaboral, correo, telefono, fechaIngreso);
        return t;
    }

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDni() {
        return dni;
    }

    public String getNombres() {
        return nombres;
    }

    public String getApellidos() {
        return apellidos;
    }

    public String getCargo() {
        return cargo;
    }

    public String getArea() {
        return area;
    }

    public String getEstadoLaboral() {
        return estadoLaboral;
    }

    public String getCorreo() {
        return correo;
    }

    public String getTelefono() {
        return telefono;
    }

    public LocalDate getFechaIngreso() {
        return fechaIngreso;
    }

    public boolean isActivo() {
        return activo;
    }

    public long getVersion() {
        return 0;
    }

    public void actualizar(String codigo, String dni, String nombres, String apellidos, String cargo,
                           String area, String estadoLaboral, String correo, String telefono,
                           LocalDate fechaIngreso) {
        this.codigo = codigo;
        this.dni = dni;
        this.nombres = nombres;
        this.apellidos = apellidos;
        this.cargo = cargo;
        this.area = area;
        this.estadoLaboral = estadoLaboral;
        this.activo = !"INACTIVO".equals(estadoLaboral);
        this.correo = correo;
        this.telefono = telefono;
        this.fechaIngreso = fechaIngreso;
    }

    public void desactivar() {
        this.activo = false;
        this.estadoLaboral = "INACTIVO";
    }
}
