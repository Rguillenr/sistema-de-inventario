package pe.hrg.construmet.controlador;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.servicio.ConsultaProduccionV4Servicio;

import java.time.LocalDate;

/** Historial de movimientos de producción, de solo lectura para conservar trazabilidad. */
@RestController
@RequestMapping("/api/produccion/registros")
public class RegistroProduccionControlador {
    private final ConsultaProduccionV4Servicio servicio;

    public RegistroProduccionControlador(ConsultaProduccionV4Servicio servicio) { this.servicio = servicio; }

    @GetMapping
    public PaginaRespuesta<ConsultaProduccionV4Servicio.MovimientoProceso> listar(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long idProducto,
            @RequestParam(required = false) Long idOrden,
            @RequestParam(required = false) Long idLote,
            @RequestParam(required = false) String etapa,
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamanio) {
        return servicio.listarRegistros(buscar, desde, hasta, idProducto, idOrden, idLote, etapa, tipo, pagina, tamanio);
    }
}
