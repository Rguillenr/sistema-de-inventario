package pe.hrg.construmet.controlador;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Las asignaciones individuales por OP no forman parte del esquema nuevo. */
@RestController
@RequestMapping("/api/produccion/ordenes/{idOrden}/personal")
public class PersonalProduccionControlador {
    private ResponseStatusException noDisponible(){return new ResponseStatusException(HttpStatus.CONFLICT,"La dotación se consulta por área en el simulador de capacidad; el esquema actual no guarda asignaciones individuales por OP.");}
    @GetMapping public void listar(@PathVariable Long idOrden){throw noDisponible();}
    @PostMapping public void asignar(@PathVariable Long idOrden){throw noDisponible();}
    @PutMapping("/{idAsignacion}") public void actualizar(@PathVariable Long idOrden,@PathVariable Long idAsignacion){throw noDisponible();}
    @DeleteMapping("/{idAsignacion}") public void cancelar(@PathVariable Long idOrden,@PathVariable Long idAsignacion){throw noDisponible();}
}
