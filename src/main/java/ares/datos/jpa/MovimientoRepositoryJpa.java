package ares.datos.jpa;

import ares.datos.MovimientoRepository;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.TipoMovimiento;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class MovimientoRepositoryJpa implements MovimientoRepository {

    @PersistenceContext
    private EntityManager em;

    @Override
    public MovimientoInventario guardar(MovimientoInventario movimiento) {
        if (movimiento.getId() == null) {
            em.persist(movimiento);
            return movimiento;
        }
        return em.merge(movimiento);
    }

    @Override
    public List<MovimientoInventario> listarRecientes(int limite) {
        if (limite <= 0) {
            return List.of();
        }
        return em.createQuery(
                        "select m from MovimientoInventario m "
                                + "join fetch m.lote l join fetch l.producto "
                                + "join fetch m.usuario left join fetch m.usuarioAnulacion "
                                + "order by m.fecha desc, m.id desc",
                        MovimientoInventario.class)
                .setMaxResults(limite)
                .getResultList();
    }



    @Override
    public List<MovimientoInventario> listarPorProducto(Long productoId) {
        return em.createQuery(
                        "select m from MovimientoInventario m join fetch m.lote l join fetch m.usuario "
                                + "left join fetch m.usuarioAnulacion "
                                + "where l.producto.id = :productoId order by m.fecha desc",
                        MovimientoInventario.class)
                .setParameter("productoId", productoId)
                .getResultList();
    }

    /** CU-08: trae de una vez el lote, su producto, el usuario y quien anuló, para la pantalla de anulación. */
    @Override
    public Optional<MovimientoInventario> buscarPorId(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return em.createQuery(
                        "select m from MovimientoInventario m join fetch m.lote l join fetch l.producto "
                                + "join fetch m.usuario left join fetch m.usuarioAnulacion where m.id = :id",
                        MovimientoInventario.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }

    /** CU-05: consultar unicamente ventas en todos los lotes del producto. CU-08-HU-02: excluye las anuladas. */
    @Override
    public List<MovimientoInventario> listarVentasPorProductoEnRango(
            Long productoId, LocalDateTime desde, LocalDateTime hastaExclusive) {
        return em.createQuery(
                        "select m from MovimientoInventario m join m.lote l "
                                + "where l.producto.id = :productoId "
                                + "and m.tipo = :tipo "
                                + "and m.anulado = false "
                                + "and m.fecha >= :desde and m.fecha < :hasta "
                                + "order by m.fecha, m.id",
                        MovimientoInventario.class)
                .setParameter("productoId", productoId)
                .setParameter("tipo", TipoMovimiento.SALIDA_VENTA)
                .setParameter("desde", desde)
                .setParameter("hasta", hastaExclusive)
                .getResultList();
    }
}
