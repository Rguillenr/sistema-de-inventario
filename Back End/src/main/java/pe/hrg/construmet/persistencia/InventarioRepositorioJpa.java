package pe.hrg.construmet.persistencia;

import pe.hrg.construmet.entidad.InventarioEntidad;
import pe.hrg.construmet.repositorio.InventarioJpaRepositorio;
import pe.hrg.construmet.modelo.Inventario;
import pe.hrg.construmet.modelo.InventarioFiltro;
import pe.hrg.construmet.modelo.InventarioOpciones;
import pe.hrg.construmet.modelo.InventarioPagina;
import pe.hrg.construmet.modelo.InventarioRepositorio;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class InventarioRepositorioJpa implements InventarioRepositorio {

    private final InventarioJpaRepositorio jpaRepositorio;

    public InventarioRepositorioJpa(InventarioJpaRepositorio jpaRepositorio) {
        this.jpaRepositorio = jpaRepositorio;
    }

    @Override
    public InventarioPagina buscar(InventarioFiltro filtro, int pagina, int tamanio) {
        PageRequest solicitud = PageRequest.of(pagina, tamanio, Sort.by("nombre").ascending());
        Page<InventarioEntidad> resultado = jpaRepositorio.findAll(criterio(filtro), solicitud);
        return new InventarioPagina(resultado.getContent().stream().map(this::aDominio).toList(),
                resultado.getNumber(), resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages());
    }

    @Override
    public List<Inventario> listarActivos() {
        return jpaRepositorio.findByActivoTrueOrderByNombreAsc().stream().map(this::aDominio).toList();
    }

    @Override
    public InventarioOpciones opciones(String tipo, String familia, String categoria) {
        return new InventarioOpciones(jpaRepositorio.listarFamilias(tipo),
                jpaRepositorio.listarCategorias(tipo, familia),
                jpaRepositorio.listarSubcategorias(tipo, familia, categoria));
    }

    @Override
    public Optional<Inventario> buscarPorId(Long id) {
        return jpaRepositorio.findById(id).map(this::aDominio);
    }

    @Override
    public Optional<Inventario> buscarPorIdParaActualizar(Long id) {
        return jpaRepositorio.buscarPorIdConBloqueo(id).map(this::aDominio);
    }

    @Override
    public boolean existeCodigo(String codigo) {
        return jpaRepositorio.existsByCodigo(codigo);
    }

    @Override
    public boolean existeCodigoEnOtroRegistro(String codigo, Long id) {
        return jpaRepositorio.existsByCodigoAndIdNot(codigo, id);
    }

    @Override
    public Inventario guardar(Inventario inventario) {
        InventarioEntidad entidad = aEntidad(inventario);
        return aDominio(jpaRepositorio.save(entidad));
    }

    private Specification<InventarioEntidad> criterio(InventarioFiltro filtro) {
        return (root, query, builder) -> {
            List<jakarta.persistence.criteria.Predicate> condiciones = new ArrayList<>();
            condiciones.add(builder.isTrue(root.get("activo")));

            if (filtro.texto() != null) {
                String contiene = "%" + filtro.texto().toLowerCase() + "%";
                condiciones.add(builder.or(
                        builder.like(builder.lower(root.get("codigo")), contiene),
                        builder.like(builder.lower(root.get("nombre")), contiene),
                        builder.like(builder.lower(root.get("familia")), contiene),
                        builder.like(builder.lower(root.get("categoria")), contiene),
                        builder.like(builder.lower(root.get("subcategoria")), contiene)));
            }
            if (filtro.tipo() != null) {
                condiciones.add(builder.equal(builder.lower(root.get("tipo")), filtro.tipo().toLowerCase()));
            }
            if (filtro.familia() != null) {
                condiciones.add(builder.equal(builder.lower(root.get("familia")), filtro.familia().toLowerCase()));
            }
            if (filtro.categoria() != null) {
                condiciones.add(builder.equal(builder.lower(root.get("categoria")), filtro.categoria().toLowerCase()));
            }
            if (filtro.subcategoria() != null) {
                condiciones.add(builder.equal(builder.lower(root.get("subcategoria")), filtro.subcategoria().toLowerCase()));
            }
            return builder.and(condiciones.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    private Inventario aDominio(InventarioEntidad entidad) {
        return new Inventario(entidad.getId(), entidad.getCodigo(), entidad.getNombre(), entidad.getTipo(),
                entidad.getFamilia(), entidad.getCategoria(), entidad.getSubcategoria(), entidad.getUnidad(),
                entidad.getMetrosPorUnidad(), entidad.getStockActual(), entidad.getStockMinimo(),
                entidad.getPrecioUnitario(), entidad.isActivo(), entidad.getVersion());
    }

    private InventarioEntidad aEntidad(Inventario inventario) {
        InventarioEntidad entidad = new InventarioEntidad();
        entidad.setId(inventario.id());
        entidad.setCodigo(inventario.codigo());
        entidad.setNombre(inventario.nombre());
        entidad.setTipo(inventario.tipo());
        entidad.setFamilia(inventario.familia());
        entidad.setCategoria(inventario.categoria());
        entidad.setSubcategoria(inventario.subcategoria());
        entidad.setUnidad(inventario.unidad());
        entidad.setMetrosPorUnidad(inventario.metrosPorUnidad());
        entidad.setStockActual(inventario.stockActual());
        entidad.setStockMinimo(inventario.stockMinimo());
        entidad.setPrecioUnitario(inventario.precioUnitario());
        entidad.setActivo(inventario.activo());
        entidad.setVersion(inventario.version());
        return entidad;
    }
}
