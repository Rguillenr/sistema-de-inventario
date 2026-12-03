package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.InventarioEnsamblajeComponenteRequest;
import pe.hrg.construmet.dto.InventarioEnsamblajeItemRequest;
import pe.hrg.construmet.dto.InventarioEnsamblajeModeloRequest;
import pe.hrg.construmet.dto.InventarioEnsamblajeMovimientoRequest;
import pe.hrg.construmet.servicio.InventarioEnsamblajeServicio;
import pe.hrg.construmet.servicio.CatalogoV4Servicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/ensamblaje/inventario")
public class InventarioEnsamblajeControlador {
    private final InventarioEnsamblajeServicio servicio;
    private final CatalogoV4Servicio catalogos;

    public InventarioEnsamblajeControlador(InventarioEnsamblajeServicio servicio, CatalogoV4Servicio catalogos) {
        this.servicio = servicio;
        this.catalogos = catalogos;
    }

    private static InventarioEnsamblajeServicio.ItemComando comando(InventarioEnsamblajeItemRequest r) {
        return new InventarioEnsamblajeServicio.ItemComando(r.codigo(), r.nombre(), r.tipoComponente(), r.especificaciones(), r.unidad(), r.stockMinimo(), r.precioUnitario());
    }

    @GetMapping
    public List<InventarioEnsamblajeServicio.ItemVista> listar(@RequestParam(required = false) String buscar, @RequestParam(required = false) Boolean activo) {
        return servicio.listar(buscar, activo);
    }

    @GetMapping("/{id}")
    public InventarioEnsamblajeServicio.ItemVista obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InventarioEnsamblajeServicio.ItemVista crear(@Valid @RequestBody InventarioEnsamblajeItemRequest r) {
        return servicio.crear(comando(r));
    }

    @PutMapping("/{id}")
    public InventarioEnsamblajeServicio.ItemVista actualizar(@PathVariable Long id, @Valid @RequestBody InventarioEnsamblajeItemRequest r) {
        return servicio.actualizar(id, comando(r));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivar(@PathVariable Long id) {
        servicio.desactivar(id);
    }

    @GetMapping("/{id}/movimientos")
    public List<InventarioEnsamblajeServicio.MovimientoVista> movimientos(@PathVariable Long id) {
        return servicio.movimientos(id);
    }

    @PostMapping("/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    public InventarioEnsamblajeServicio.MovimientoVista ajustar(@PathVariable Long id, @Valid @RequestBody InventarioEnsamblajeMovimientoRequest r) {
        return servicio.ajustar(id, new InventarioEnsamblajeServicio.MovimientoComando(r.tipo(), r.cantidad(), r.claveIdempotencia(), r.observacion()));
    }

    @GetMapping("/productos/{idProducto}/componentes")
    public List<InventarioEnsamblajeServicio.ComponenteProductoVista> componentes(@PathVariable Long idProducto) {
        return servicio.listaComponentes(idProducto);
    }

    @PostMapping("/productos/{idProducto}/componentes")
    @ResponseStatus(HttpStatus.CREATED)
    public InventarioEnsamblajeServicio.ComponenteProductoVista agregarComponente(@PathVariable Long idProducto, @Valid @RequestBody InventarioEnsamblajeComponenteRequest r) {
        return servicio.agregarComponente(idProducto, new InventarioEnsamblajeServicio.ComponenteComando(r.idInventarioEnsamblaje(), r.cantidadPorUnidad(), r.observacion()));
    }

    @DeleteMapping("/productos/{idProducto}/componentes/{idDetalle}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarComponente(@PathVariable Long idProducto, @PathVariable Long idDetalle) {
        servicio.quitarComponente(idProducto, idDetalle);
    }

    @PutMapping("/productos/{idProducto}/componentes/{idDetalle}")
    public InventarioEnsamblajeServicio.ComponenteProductoVista actualizarComponente(@PathVariable Long idProducto, @PathVariable Long idDetalle, @Valid @RequestBody InventarioEnsamblajeComponenteRequest r) {
        return servicio.actualizarComponente(idProducto, idDetalle, new InventarioEnsamblajeServicio.ComponenteComando(r.idInventarioEnsamblaje(), r.cantidadPorUnidad(), r.observacion()));
    }

    @GetMapping("/productos/{idProducto}/modelos")
    public List<CatalogoV4Servicio.Modelo> modelos(@PathVariable Long idProducto) {
        return catalogos.modelosPorProducto(idProducto);
    }

    @PostMapping("/productos/{idProducto}/modelos")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoV4Servicio.Modelo crearModelo(@PathVariable Long idProducto, @Valid @RequestBody InventarioEnsamblajeModeloRequest r) {
        return catalogos.guardarModelo(idProducto, null, comando(r));
    }

    @PutMapping("/productos/{idProducto}/modelos/{idModelo}")
    public CatalogoV4Servicio.Modelo actualizarModelo(@PathVariable Long idProducto, @PathVariable Long idModelo, @Valid @RequestBody InventarioEnsamblajeModeloRequest r) {
        return catalogos.guardarModelo(idProducto, idModelo, comando(r));
    }

    @DeleteMapping("/productos/{idProducto}/modelos/{idModelo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivarModelo(@PathVariable Long idProducto, @PathVariable Long idModelo) {
        catalogos.eliminarModelo(idProducto, idModelo);
    }

    private static CatalogoV4Servicio.ModeloEntrada comando(InventarioEnsamblajeModeloRequest r) {
        return new CatalogoV4Servicio.ModeloEntrada(r.codigo(), r.nombre(), r.descripcion(),
                r.componentes() == null ? List.of() : r.componentes().stream()
                        .map(c -> new CatalogoV4Servicio.ModeloComponenteEntrada(c.idInventario(), c.cantidadPorUnidad(), c.observacion(), c.area()))
                        .toList());
    }
}
