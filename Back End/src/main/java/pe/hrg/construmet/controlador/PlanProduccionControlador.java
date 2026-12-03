package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.PlanProduccionActualizarSecuenciaRequest;
import pe.hrg.construmet.dto.PlanProduccionCrearPlanRequest;
import pe.hrg.construmet.dto.PlanProduccionDividirLoteRequest;
import pe.hrg.construmet.dto.PlanProduccionIdCreado;
import pe.hrg.construmet.dto.PlanProduccionReordenarRequest;
import pe.hrg.construmet.dto.PlanProduccionSimulacionRequest;
import pe.hrg.construmet.servicio.PlanProduccionV4Servicio;
import pe.hrg.construmet.servicio.SimulacionCapacidadServicio;
import pe.hrg.construmet.servicio.CalculadoraComprasV4Servicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/produccion/maestras")
public class PlanProduccionControlador {
    private final PlanProduccionV4Servicio servicio;
    private final SimulacionCapacidadServicio capacidadServicio;
    private final CalculadoraComprasV4Servicio calculadoraCompras;

    public PlanProduccionControlador(PlanProduccionV4Servicio servicio, SimulacionCapacidadServicio capacidadServicio, CalculadoraComprasV4Servicio calculadoraCompras) {
        this.servicio = servicio;
        this.capacidadServicio = capacidadServicio;
        this.calculadoraCompras = calculadoraCompras;
    }

    @GetMapping
    public List<PlanProduccionV4Servicio.PlanResumen> listar() {
        return servicio.listar();
    }

    @GetMapping("/asignaciones/activas")
    public List<Object> asignacionesActivas() {
        // El nuevo esquema no reserva demanda al planificar; el pedido se atribuye al despachar.
        return List.of();
    }

    @GetMapping("/{id}")
    public PlanProduccionV4Servicio.PlanDetalle obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        servicio.eliminar(id);
    }

    @PutMapping("/{id}/secuencia")
    public PlanProduccionV4Servicio.PlanDetalle actualizarSecuencia(@PathVariable Long id,
                                                                  @RequestBody PlanProduccionActualizarSecuenciaRequest request) {
        return servicio.actualizarSecuencia(id, request.secuencia());
    }

    @PutMapping("/{id}/ordenes/secuencia")
    public PlanProduccionV4Servicio.PlanDetalle reordenarOrdenes(@PathVariable Long id,
                                                               @RequestBody PlanProduccionReordenarRequest request) {
        return servicio.reordenarOrdenes(id, request.idsEnOrden());
    }

    @PutMapping("/{id}/ordenes/{idOrden}/lotes/secuencia")
    public PlanProduccionV4Servicio.PlanDetalle reordenarLotes(@PathVariable Long id, @PathVariable Long idOrden,
                                                             @RequestBody PlanProduccionReordenarRequest request) {
        return servicio.reordenarLotes(id, idOrden, request.idsEnOrden());
    }

    @PostMapping("/{id}/ordenes/{idOrden}/lotes/{idLote}/dividir")
    public PlanProduccionV4Servicio.PlanDetalle dividirLote(@PathVariable Long id, @PathVariable Long idOrden,
                                                          @PathVariable Long idLote,
                                                          @Valid @RequestBody PlanProduccionDividirLoteRequest request) {
        return servicio.dividirLote(id, idOrden, idLote, request.cantidad());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanProduccionIdCreado crear(@Valid @RequestBody PlanProduccionCrearPlanRequest r) {
        return new PlanProduccionIdCreado(servicio.crear(new PlanProduccionV4Servicio.CrearPlan(r.codigo(), r.descripcion(), r.prioridad(), r.fechaInicio(), r.fechaObjetivo(), r.observacion(),
                r.ordenes() == null ? null : r.ordenes().stream().map(o -> new PlanProduccionV4Servicio.OrdenEntrada(o.idProducto(), o.prioridad(),
                        o.asignaciones() == null ? null : o.asignaciones().stream().map(a -> new PlanProduccionV4Servicio.DetalleSeleccionado(a.idDetalle(), a.cantidad())).toList(),
                        o.modelos() == null ? null : o.modelos().stream().map(m -> new PlanProduccionV4Servicio.ModeloEntrada(m.idModelo(),m.destino(),m.faseObjetivoStock(),m.cantidad())).toList(),o.cantidadStock())).toList())));
    }

    @PostMapping("/{id}/simular-capacidad")
    public SimulacionCapacidadServicio.SimulacionVista simular(@PathVariable Long id, @Valid @RequestBody PlanProduccionSimulacionRequest r) {
        return capacidadServicio.simular(id, new SimulacionCapacidadServicio.SimulacionComando(
                r.horasSemana(), r.capacidades() == null ? null : r.capacidades().stream()
                .map(c -> new SimulacionCapacidadServicio.CapacidadEtapa(c.etapa(), c.trabajadoresDisponibles(), r.horasSemana())).toList()));
    }

    @PostMapping("/calcular-compras")
    public CalculadoraComprasV4Servicio.Resultado calcularCompras(@RequestBody List<@NotNull @Positive Long> idsPmp) {
        return calculadoraCompras.calcular(idsPmp);
    }
}
