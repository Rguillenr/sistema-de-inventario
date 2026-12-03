package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.InventarioEntidad;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface InventarioJpaRepositorio extends JpaRepository<InventarioEntidad, Long>,
        JpaSpecificationExecutor<InventarioEntidad> {

    List<InventarioEntidad> findByActivoTrueOrderByNombreAsc();

    boolean existsByCodigo(String codigo);

    boolean existsByIdAndActivoTrue(Long id);

    boolean existsByCodigoAndIdNot(String codigo, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select articulo from InventarioEntidad articulo where articulo.id = :id")
    Optional<InventarioEntidad> buscarPorIdConBloqueo(@Param("id") Long id);

    @Query("select distinct a.familia from InventarioEntidad a where a.activo = true "
            + "and (:tipo is null or lower(a.tipo) = lower(:tipo)) order by a.familia")
    List<String> listarFamilias(@Param("tipo") String tipo);

    @Query("select distinct a.categoria from InventarioEntidad a where a.activo = true "
            + "and (:tipo is null or lower(a.tipo) = lower(:tipo)) "
            + "and (:familia is null or lower(a.familia) = lower(:familia)) order by a.categoria")
    List<String> listarCategorias(@Param("tipo") String tipo, @Param("familia") String familia);

    @Query("select distinct a.subcategoria from InventarioEntidad a where a.activo = true "
            + "and a.subcategoria is not null and trim(a.subcategoria) <> '' "
            + "and (:tipo is null or lower(a.tipo) = lower(:tipo)) "
            + "and (:familia is null or lower(a.familia) = lower(:familia)) "
            + "and (:categoria is null or lower(a.categoria) = lower(:categoria)) order by a.subcategoria")
    List<String> listarSubcategorias(@Param("tipo") String tipo, @Param("familia") String familia,
                                     @Param("categoria") String categoria);
}
