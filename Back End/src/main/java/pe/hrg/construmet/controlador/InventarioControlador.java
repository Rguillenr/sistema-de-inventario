package pe.hrg.construmet.controlador;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import java.time.LocalDateTime;
import pe.hrg.construmet.dto.EditarMovimientoInventarioRequest;
import pe.hrg.construmet.dto.EntregaConsumibleRequest;
import pe.hrg.construmet.servicio.InventarioComando;
import pe.hrg.construmet.modelo.InventarioOpciones;
import pe.hrg.construmet.modelo.InventarioPagina;
import pe.hrg.construmet.dto.InventarioRequest;
import pe.hrg.construmet.dto.InventarioResponse;
import pe.hrg.construmet.servicio.InventarioServicio;
import pe.hrg.construmet.modelo.MovimientoInventarioPagina;
import pe.hrg.construmet.dto.MovimientoInventarioRequest;
import pe.hrg.construmet.dto.MovimientoInventarioResponse;
import pe.hrg.construmet.servicio.MovimientoInventarioServicio;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.servicio.RegistrarMovimientoCommand;
import pe.hrg.construmet.dto.RegistroInventarioResponse;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/inventario")
public class InventarioControlador {

    private final InventarioServicio servicio;
    private final MovimientoInventarioServicio movimientoServicio;

    public InventarioControlador(InventarioServicio servicio, MovimientoInventarioServicio movimientoServicio) {
        this.servicio = servicio;
        this.movimientoServicio = movimientoServicio;
    }

    @GetMapping
    public PaginaRespuesta<InventarioResponse> listar(
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String familia,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String subcategoria,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanio) {
        InventarioPagina resultado = servicio.buscar(buscar, tipo, familia, categoria, subcategoria, pagina, tamanio);
        return PaginaRespuesta.desde(resultado.elementos(), resultado.pagina(), resultado.tamanio(),
                resultado.totalElementos(), resultado.totalPaginas(), InventarioResponse::desde);
    }

    @GetMapping("/catalogos")
    public InventarioOpciones catalogos(@RequestParam(required = false) String tipo,
                                        @RequestParam(required = false) String familia,
                                        @RequestParam(required = false) String categoria) {
        return servicio.opciones(tipo, familia, categoria);
    }

    @GetMapping("/todos")
    public List<InventarioResponse> listarTodosActivos() {
        return servicio.listarActivos().stream().map(InventarioResponse::desde).toList();
    }

    @GetMapping("/{id}")
    public InventarioResponse obtener(@PathVariable Long id) {
        return InventarioResponse.desde(servicio.obtener(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InventarioResponse crear(@Valid @RequestBody InventarioRequest request) {
        return InventarioResponse.desde(servicio.crear(comando(request)));
    }

    @PutMapping("/{id}")
    public InventarioResponse actualizar(@PathVariable Long id, @Valid @RequestBody InventarioRequest request) {
        return InventarioResponse.desde(servicio.actualizar(id, comando(request)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivar(@PathVariable Long id) {
        servicio.desactivar(id);
    }

    @GetMapping("/{id}/movimientos")
    public PaginaRespuesta<MovimientoInventarioResponse> movimientos(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanio) {
        MovimientoInventarioPagina resultado = movimientoServicio.listar(id, pagina, tamanio);
        return PaginaRespuesta.desde(resultado.elementos(), resultado.pagina(), resultado.tamanio(),
                resultado.totalElementos(), resultado.totalPaginas(), MovimientoInventarioResponse::desde);
    }

    @PostMapping("/{id}/movimientos")
    public ResponseEntity<MovimientoInventarioResponse> registrarMovimiento(
            @PathVariable Long id, @Valid @RequestBody MovimientoInventarioRequest request) {
        var comando = new RegistrarMovimientoCommand(
                request.tipo(), request.cantidad(), request.claveIdempotencia().trim(),
                normalizar(request.referencia()), normalizar(request.observacion()));
        var resultado = movimientoServicio.registrar(id, comando);
        var respuesta = MovimientoInventarioResponse.desde(resultado.movimiento());
        return resultado.repetido()
                ? ResponseEntity.ok(respuesta)
                : ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @PostMapping("/{id}/entregas-consumible")
    public ResponseEntity<MovimientoInventarioResponse> registrarEntregaConsumible(
            @PathVariable Long id, @Valid @RequestBody EntregaConsumibleRequest request) {
        var resultado = movimientoServicio.registrarEntregaConsumible(id, request.idTrabajador(), request.cantidad(),
                request.claveIdempotencia().trim(), normalizar(request.descripcion()));
        var respuesta = MovimientoInventarioResponse.desde(resultado.movimiento());
        return resultado.repetido() ? ResponseEntity.ok(respuesta)
                : ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @GetMapping("/registros")
    public PaginaRespuesta<RegistroInventarioResponse> registros(
            @RequestParam(required = false) Long idTrabajador,
            @RequestParam(required = false) Long idInventario,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta,
            @RequestParam(required = false) String buscar,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamanio) {
        LocalDateTime desdeHora = desde == null ? null : desde.atStartOfDay();
        LocalDateTime hastaExclusivo = hasta == null ? null : hasta.plusDays(1).atStartOfDay();
        var resultado = movimientoServicio.buscarRegistros(idTrabajador, idInventario, tipo,
                desdeHora, hastaExclusivo, buscar, pagina, tamanio);
        return PaginaRespuesta.desde(resultado.elementos(), resultado.pagina(), resultado.tamanio(),
                resultado.totalElementos(), resultado.totalPaginas(), RegistroInventarioResponse::desde);
    }

    @PutMapping("/movimientos/{id}")
    public MovimientoInventarioResponse editarMovimiento(@PathVariable Long id,
            @Valid @RequestBody EditarMovimientoInventarioRequest request) {
        throw new ConflictoNegocioException("El historial de inventario es inmutable; registra un nuevo ajuste para corregir el saldo.");
    }

    @DeleteMapping("/movimientos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void anularMovimiento(@PathVariable Long id) {
        throw new ConflictoNegocioException("El historial de inventario es inmutable; registra un nuevo ajuste para corregir el saldo.");
    }

    private InventarioComando comando(InventarioRequest request) {
        return new InventarioComando(request.codigo().trim(), request.nombre().trim(), request.tipo().trim(),
                request.familia().trim(), request.categoria().trim(), normalizar(request.subcategoria()),
                request.unidad().trim(), request.metrosPorUnidad(), request.stockMinimo(), request.precioUnitario());
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
