package ares.datos.memoria;

import ares.datos.LoteRepository;
import ares.negocio.dominio.Lote;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class LoteRepositoryEnMemoria implements LoteRepository {

    private final List<Lote> lotes = new ArrayList<>();

    @Override
    public Optional<Lote> buscarPorId(Long id) {
        return id == null || id < 1 || id > lotes.size()
                ? Optional.empty() : Optional.of(lotes.get(id.intValue() - 1));
    }

    @Override
    public Lote guardar(Lote lote) {
        if (!lotes.contains(lote)) {
            lotes.add(lote);
        }
        return lote;
    }

    @Override
    public List<Lote> listarConExistenciaYVencimiento() {
        // sorted() es estable: a igual fecha queda el orden de inserción (el del id en la BD real).
        return lotes.stream()
                .filter(l -> l.getCantidadDisponible() > 0 && l.getFechaVencimiento() != null)
                .sorted(Comparator.comparing(Lote::getFechaVencimiento))
                .toList();
    }

    public List<Lote> todos() {
        return new ArrayList<>(lotes);
    }
}