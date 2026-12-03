package pe.hrg.construmet.controlador;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.servicio.ConsultaProduccionV4Servicio;

/** Consulta única de saldos de producto habilitado, pintado y ensamblado. */
@RestController
@RequestMapping("/api/produccion/inventario")
public class InventarioProduccionControlador {
    private final ConsultaProduccionV4Servicio servicio;

    public InventarioProduccionControlador(ConsultaProduccionV4Servicio servicio) { this.servicio = servicio; }

    @GetMapping
    public PaginaRespuesta<ConsultaProduccionV4Servicio.SaldoProceso> saldos(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) String etapa,
            @RequestParam(required = false) String clasificacion,
            @RequestParam(required = false) Long idOrden,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanio) {
        return servicio.listarSaldosProceso(buscar, etapa, clasificacion, idOrden, pagina, tamanio);
    }
}
