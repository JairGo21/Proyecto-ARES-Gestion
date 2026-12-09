package ares.datos;

import ares.negocio.dominio.Lote;

import java.util.List;
import java.util.Optional;

public interface LoteRepository {

    Optional<Lote> buscarPorId(Long id);

    Lote guardar(Lote lote);

    /**
     * Lotes con existencias y con fecha de vencimiento, con su producto ya cargado, del vencimiento
     * más cercano al más lejano (a igual fecha, por id). Solo lectura: lo usa CU-01.
     */
    List<Lote> listarConExistenciaYVencimiento();
}
