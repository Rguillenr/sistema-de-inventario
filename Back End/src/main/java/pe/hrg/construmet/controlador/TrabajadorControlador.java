package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.TrabajadorRequest;
import pe.hrg.construmet.servicio.TrabajadorServicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/trabajadores")
public class TrabajadorControlador {
    private final TrabajadorServicio servicio;

    public TrabajadorControlador(TrabajadorServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<TrabajadorServicio.TrabajadorVista> listar(@RequestParam(required = false) String buscar, @RequestParam(required = false) Boolean activo) {
        return servicio.listar(buscar, activo);
    }

    @GetMapping("/{id}")
    public TrabajadorServicio.TrabajadorVista obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TrabajadorServicio.TrabajadorVista crear(@Valid @RequestBody TrabajadorRequest request) {
        return servicio.crear(comando(request));
    }

    @PutMapping("/{id}")
    public TrabajadorServicio.TrabajadorVista actualizar(@PathVariable Long id, @Valid @RequestBody TrabajadorRequest request) {
        return servicio.actualizar(id, comando(request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivar(@PathVariable Long id) {
        servicio.desactivar(id);
    }

    private TrabajadorServicio.TrabajadorComando comando(TrabajadorRequest r) {
        return new TrabajadorServicio.TrabajadorComando(r.codigo(), r.dni(), r.nombres(), r.apellidos(),
                r.cargo(), r.area(), r.estadoLaboral(), r.correo(), r.telefono(), r.fechaIngreso());
    }
}
