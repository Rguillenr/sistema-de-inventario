package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.ProductoEntidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductoJpaRepositorio extends JpaRepository<ProductoEntidad, Long> {
    Optional<ProductoEntidad> findBySkuAndActivoTrue(String sku);

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    boolean existsByIdAndActivoTrue(Long id);

    @Query("select p from ProductoEntidad p left join fetch p.inventario where (:buscar is null or lower(p.sku) like lower(concat('%', :buscar, '%')) or lower(p.nombre) like lower(concat('%', :buscar, '%')) or lower(p.rubro) like lower(concat('%', :buscar, '%')) or lower(p.tipo) like lower(concat('%', :buscar, '%'))) order by p.nombre")
    List<ProductoEntidad> buscar(@Param("buscar") String buscar);

    @Query("select p from ProductoEntidad p left join fetch p.inventario where p.id = :id")
    Optional<ProductoEntidad> buscarPorId(@Param("id") Long id);
}
