package ares.datos.memoria;

import ares.datos.MovimientoRepository;
import ares.negocio.dominio.MovimientoInventario;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class MovimientoRepositoryEnMemoria implements MovimientoRepository {

    private final List<MovimientoInventario> movimientos = new ArrayList<>();

    @Override
    public MovimientoInventario guardar(MovimientoInventario movimiento) {
        if (!movimientos.contains(movimiento)) {
            movimientos.add(movimiento);
        }
        return movimiento;
    }


    @Override
    public List<MovimientoInventario> listarRecientes(int limite) {
        if (limite <= 0) {
            return List.of();
        }
        return movimientos.stream()
                .sorted(Comparator.comparing(MovimientoInventario::getFecha).reversed()
                        .thenComparing(MovimientoInventario::getId,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(limite)
                .toList();
    }


    @Override
    public List<MovimientoInventario> listarPorProducto(Long productoId) {
        return movimientos.stream()
                .filter(m -> Objects.equals(m.getLote().getProducto().getId(), productoId))
                .sorted(Comparator.comparing(MovimientoInventario::getFecha).reversed())
                .toList();
    }

    /** No asigna ids al guardar: las pruebas los ponen con DatosDePrueba.asignarId. */
    @Override
    public Optional<MovimientoInventario> buscarPorId(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return movimientos.stream().filter(m -> id.equals(m.getId())).findFirst();
    }

    public List<MovimientoInventario> todos() {
        return new ArrayList<>(movimientos);
    }
}