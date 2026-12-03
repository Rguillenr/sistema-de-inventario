package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.EjecucionProduccionAvanceRequest;
import pe.hrg.construmet.dto.EjecucionProduccionDespachoRequest;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.servicio.ConsultaProduccionV4Servicio;
import pe.hrg.construmet.servicio.EjecucionProduccionV4Servicio;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/produccion/ordenes")
public class EjecucionProduccionControlador {
    private final EjecucionProduccionV4Servicio servicio;
    private final ConsultaProduccionV4Servicio consultas;

    public EjecucionProduccionControlador(EjecucionProduccionV4Servicio servicio, ConsultaProduccionV4Servicio consultas) {
        this.servicio = servicio;
        this.consultas = consultas;
    }

    @GetMapping
    public PaginaRespuesta<ConsultaProduccionV4Servicio.OrdenResumen> listar(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long idMaestra,
            @RequestParam(required = false) Long idPedido,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanio) {
        return consultas.listarOrdenes(buscar, estado, idMaestra, idPedido, pagina, tamanio);
    }

    @GetMapping("/{id}")
    public ConsultaProduccionV4Servicio.OrdenDetalle obtener(@PathVariable Long id) {
        return consultas.obtenerOrden(id);
    }

    @PostMapping("/{id}/iniciar")
    public EjecucionProduccionV4Servicio.InicioVista iniciar(@PathVariable Long id) {
        return servicio.iniciar(id);
    }

    @PostMapping("/{id}/avances")
    @ResponseStatus(HttpStatus.CREATED)
    public EjecucionProduccionV4Servicio.AvanceVista registrar(@PathVariable Long id, @Valid @RequestBody EjecucionProduccionAvanceRequest r) {
        return servicio.registrar(id, new EjecucionProduccionV4Servicio.Avance(r.idModelo(),r.idLote(),r.etapa(),r.destino(),r.faseObjetivoStock(),r.cantidad(),r.idTrabajador(),r.idUsuario(),r.horas(),r.claveIdempotencia(),r.esPrueba(),r.observacion()));
    }

    @GetMapping("/{id}/avances")
    public List<EjecucionProduccionV4Servicio.AvanceVista> listar(@PathVariable Long id) {
        return servicio.listar(id);
    }

    @GetMapping("/{id}/lineas-despacho")
    public List<ConsultaProduccionV4Servicio.LineaDespacho> lineasDespacho(@PathVariable Long id) {
        return consultas.lineasDespachables(id);
    }

    @PostMapping("/{id}/despachos")
    @ResponseStatus(HttpStatus.CREATED)
    public EjecucionProduccionV4Servicio.DespachoVista despachar(@PathVariable Long id, @Valid @RequestBody EjecucionProduccionDespachoRequest r) {
        return servicio.despachar(id, new EjecucionProduccionV4Servicio.Despacho(r.idModelo(), r.idLote(), r.idDetallePedido(), r.cantidad(), r.claveIdempotencia(), r.esPrueba(), r.observacion(), r.idUsuario()));
    }
}
