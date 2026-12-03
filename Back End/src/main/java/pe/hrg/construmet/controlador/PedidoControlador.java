package pe.hrg.construmet.controlador;


import pe.hrg.construmet.dto.PedidoRequest;
import pe.hrg.construmet.servicio.PedidoV4Servicio;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/pedidos")
public class PedidoControlador {
    private final PedidoV4Servicio servicio;
    public PedidoControlador(PedidoV4Servicio servicio) { this.servicio=servicio; }

    @GetMapping public List<PedidoV4Servicio.PedidoVista> listar(@RequestParam(required=false) String estado) { return servicio.listar(estado); }
    @GetMapping("/{id}") public PedidoV4Servicio.PedidoVista obtener(@PathVariable Long id) { return servicio.obtener(id); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public PedidoV4Servicio.PedidoVista crear(@Valid @RequestBody PedidoRequest r) { return servicio.crear(comando(r)); }
    @PutMapping("/{id}") public PedidoV4Servicio.PedidoVista actualizar(@PathVariable Long id,@Valid @RequestBody PedidoRequest r) { return servicio.actualizar(id,comando(r)); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void eliminar(@PathVariable Long id) { servicio.eliminar(id); }

    @PostMapping(value="/importar-csv", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public PedidoV4Servicio.ImportacionVista importarCsv(@RequestParam("archivo") MultipartFile archivo) throws java.io.IOException {
        if (archivo.isEmpty() || archivo.getSize() > 5_000_000) throw new IllegalArgumentException("Selecciona un CSV no vacío de máximo 5 MB.");
        return servicio.importarCsv(new String(archivo.getBytes(), java.nio.charset.StandardCharsets.UTF_8));
    }

    @PostMapping(value="/importar-excel", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public PedidoV4Servicio.ImportacionVista importarExcel(@RequestParam("archivo") MultipartFile archivo) throws java.io.IOException {
        if (archivo.isEmpty() || archivo.getSize() > 5_000_000) throw new IllegalArgumentException("Selecciona un Excel no vacÃ­o de mÃ¡ximo 5 MB.");
        String nombre = archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename().toLowerCase(java.util.Locale.ROOT);
        if (!nombre.endsWith(".xlsx")) throw new IllegalArgumentException("Selecciona un archivo de Excel .xlsx.");
        return servicio.importarExcel(archivo.getBytes());
    }

    private static PedidoV4Servicio.Comando comando(PedidoRequest r) {
        List<PedidoV4Servicio.LineaEntrada> lineas = r.detalles() == null ? null : r.detalles().stream()
                .map(d -> new PedidoV4Servicio.LineaEntrada(d.idProducto(), d.idModelo(), d.cantidad(), d.precioUnitario(), d.observacion()))
                .toList();
        return new PedidoV4Servicio.Comando(r.codigo(), r.idCliente(), r.fechaEmision(), r.fechaRequerimiento(), r.observacion(), lineas);
    }
}
