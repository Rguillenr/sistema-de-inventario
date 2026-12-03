package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.ActualizarUsuarioRequest;
import pe.hrg.construmet.dto.CambioPasswordRequest;
import pe.hrg.construmet.dto.CrearUsuarioRequest;
import pe.hrg.construmet.servicio.UsuarioAdministracionServicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioControlador {
    private final UsuarioAdministracionServicio servicio;

    public UsuarioControlador(UsuarioAdministracionServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<UsuarioAdministracionServicio.UsuarioVista> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public UsuarioAdministracionServicio.UsuarioVista obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioAdministracionServicio.UsuarioVista crear(@Valid @RequestBody CrearUsuarioRequest r) {
        return servicio.crear(new UsuarioAdministracionServicio.CrearUsuario(r.idTrabajador(), r.nombreUsuario(),
                r.password(), r.rol(), r.debeCambiarPassword()));
    }

    @PutMapping("/{id}")
    public UsuarioAdministracionServicio.UsuarioVista actualizar(@PathVariable Long id,
            @Valid @RequestBody ActualizarUsuarioRequest r) {
        return servicio.actualizar(id, new UsuarioAdministracionServicio.ActualizarUsuario(r.idTrabajador(),
                r.nombreUsuario(), r.rol(), r.activo(), r.debeCambiarPassword()));
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarPassword(@PathVariable Long id, @Valid @RequestBody CambioPasswordRequest r) {
        servicio.cambiarPassword(id,
                new UsuarioAdministracionServicio.CambioPassword(r.password(), r.debeCambiarPassword()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivar(@PathVariable Long id) {
        servicio.desactivar(id);
    }
}
