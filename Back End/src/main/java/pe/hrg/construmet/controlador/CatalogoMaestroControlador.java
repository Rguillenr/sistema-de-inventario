package pe.hrg.construmet.controlador;
import pe.hrg.construmet.servicio.CatalogoV4Servicio;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class CatalogoMaestroControlador {
    private final CatalogoV4Servicio servicio;

    public CatalogoMaestroControlador(CatalogoV4Servicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/clientes")
    public List<CatalogoV4Servicio.Cliente> clientes(@RequestParam(required = false) String buscar) {
        return servicio.clientes(buscar);
    }

    @GetMapping("/api/clientes/{id}")
    public CatalogoV4Servicio.Cliente cliente(@PathVariable Long id) {
        return servicio.cliente(id);
    }

    @PostMapping("/api/clientes")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoV4Servicio.Cliente crearCliente(@RequestBody CatalogoV4Servicio.ClienteEntrada x) {
        return servicio.crearCliente(x);
    }

    @PutMapping("/api/clientes/{id}")
    public CatalogoV4Servicio.Cliente actualizarCliente(@PathVariable Long id, @RequestBody CatalogoV4Servicio.ClienteEntrada x) {
        return servicio.actualizarCliente(id, x);
    }

    @DeleteMapping("/api/clientes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivarCliente(@PathVariable Long id) {
        servicio.desactivarCliente(id);
    }

    @GetMapping("/api/proveedores")
    public List<CatalogoV4Servicio.Proveedor> proveedores(@RequestParam(required = false) String buscar) {
        return servicio.proveedores(buscar);
    }

    @GetMapping("/api/proveedores/{id}")
    public CatalogoV4Servicio.Proveedor proveedor(@PathVariable Long id) {
        return servicio.proveedor(id);
    }

    @PostMapping("/api/proveedores")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoV4Servicio.Proveedor crearProveedor(@RequestBody CatalogoV4Servicio.ProveedorEntrada x) {
        return servicio.crearProveedor(x);
    }

    @PutMapping("/api/proveedores/{id}")
    public CatalogoV4Servicio.Proveedor actualizarProveedor(@PathVariable Long id, @RequestBody CatalogoV4Servicio.ProveedorEntrada x) {
        return servicio.actualizarProveedor(id, x);
    }

    @DeleteMapping("/api/proveedores/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivarProveedor(@PathVariable Long id) {
        servicio.desactivarProveedor(id);
    }

    @GetMapping("/api/productos")
    public List<CatalogoV4Servicio.Producto> productos(@RequestParam(required = false) String buscar) {
        return servicio.productos(buscar);
    }

    @GetMapping("/api/productos/{id}")
    public CatalogoV4Servicio.ProductoDetalle producto(@PathVariable Long id) {
        return servicio.producto(id);
    }

    @PostMapping("/api/productos")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoV4Servicio.ProductoDetalle crearProducto(@RequestBody CatalogoV4Servicio.ProductoEntrada x) {
        return servicio.crearProducto(x);
    }

    @PutMapping("/api/productos/{id}")
    public CatalogoV4Servicio.ProductoDetalle actualizarProducto(@PathVariable Long id, @RequestBody CatalogoV4Servicio.ProductoEntrada x) {
        return servicio.actualizarProducto(id, x);
    }

    @DeleteMapping("/api/productos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desactivarProducto(@PathVariable Long id) {
        servicio.desactivarProducto(id);
    }

    @GetMapping("/api/productos/{id}/tiempos")
    public CatalogoV4Servicio.Tiempos tiempos(@PathVariable Long id) {
        return servicio.tiempos(id);
    }

    @GetMapping("/api/productos/{id}/modelos")
    public List<CatalogoV4Servicio.Modelo> modelos(@PathVariable Long id) {
        return servicio.modelosPorProducto(id);
    }


    @PutMapping("/api/productos/{id}/tiempos")
    public CatalogoV4Servicio.Tiempos guardarTiempos(@PathVariable Long id, @RequestBody CatalogoV4Servicio.TiemposEntrada x) {
        return servicio.guardarTiempos(id, x);
    }
}
