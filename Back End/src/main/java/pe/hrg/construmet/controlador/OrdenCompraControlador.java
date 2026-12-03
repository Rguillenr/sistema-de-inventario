package pe.hrg.construmet.controlador;
import pe.hrg.construmet.servicio.CrearOrdenCompraCommand;
import pe.hrg.construmet.dto.CrearOrdenCompraRequest;
import pe.hrg.construmet.servicio.OrdenCompraV4Servicio;
import pe.hrg.construmet.servicio.OrdenCompraVista;
import pe.hrg.construmet.servicio.RegistrarRecepcionCommand;
import pe.hrg.construmet.dto.RegistrarRecepcionRequest;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/compras/ordenes")
public class OrdenCompraControlador {
    private final OrdenCompraV4Servicio servicio;

    public OrdenCompraControlador(OrdenCompraV4Servicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<OrdenCompraVista> listarPorPedido(@RequestParam(required = false) Long idPedido) {
        return idPedido == null ? servicio.listarTodas() : servicio.listarPorPedido(idPedido);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrdenCompraVista crear(@Valid @RequestBody CrearOrdenCompraRequest request) {
        return servicio.crear(comando(request));
    }

    @PutMapping("/{id}")
    public OrdenCompraVista actualizarBorrador(@PathVariable Long id, @Valid @RequestBody CrearOrdenCompraRequest request) {
        return servicio.actualizarBorrador(id, comando(request));
    }

    @GetMapping("/{id}")
    public OrdenCompraVista obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping("/{id}/enviar")
    public OrdenCompraVista enviar(@PathVariable Long id) {
        return servicio.enviar(id);
    }

    @PostMapping("/{id}/detalles/{idDetalle}/recepciones")
    public ResponseEntity<OrdenCompraVista> recibir(@PathVariable Long id, @PathVariable Long idDetalle,
                                                    @Valid @RequestBody RegistrarRecepcionRequest request) {
        var comando = new RegistrarRecepcionCommand(request.fecha(), normalizar(request.numeroDocumento()),
                request.claveIdempotencia().trim(), request.cantidad(), request.precioUnitario(),
                normalizar(request.observacion()));
        var resultado = servicio.recibir(id, idDetalle, comando);
        return resultado.repetida()
                ? ResponseEntity.ok(resultado.orden())
                : ResponseEntity.status(HttpStatus.CREATED).body(resultado.orden());
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private CrearOrdenCompraCommand comando(CrearOrdenCompraRequest request) {
        var lineas = request.detalles().stream().map(linea -> new CrearOrdenCompraCommand.LineaCommand(
                linea.idInventario(), linea.idInventarioEnsamblaje(), linea.cantidad(), linea.precioEstimado(), normalizar(linea.observacion()))).toList();
        return new CrearOrdenCompraCommand(request.idPedido(), request.idProveedor(), request.codigo().trim(), request.fecha(), normalizar(request.observacion()), lineas);
    }
}
