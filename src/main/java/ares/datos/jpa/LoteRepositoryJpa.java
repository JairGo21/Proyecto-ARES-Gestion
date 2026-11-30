package ares.datos.jpa;

import ares.datos.LoteRepository;
import ares.negocio.dominio.Lote;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class LoteRepositoryJpa implements LoteRepository {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Optional<Lote> buscarPorId(Long id) {
        return Optional.ofNullable(em.find(Lote.class, id));
    }

    @Override
    public List<Lote> listarConExistenciaYVencimiento() {
        return em.createQuery("""
                select l from Lote l
                join fetch l.producto
                where l.cantidadDisponible > 0 and l.fechaVencimiento is not null
                order by l.fechaVencimiento asc, l.id asc
                """, Lote.class).getResultList();
    }

    @Override
    public Lote guardar(Lote lote) {
        if (lote.getId() == null) {
            em.persist(lote);
            return lote;
        }
        return em.merge(lote);
    }
}
