package ares.negocio.servicio;

import ares.datos.LoteRepository;
import ares.negocio.dominio.Lote;
import ares.utilidades.FechaHoraBogota;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * CU-01: lotes próximos a vencer. En esta historia (HU-01) solo se consulta: ningún método
 * escribe en el inventario ni en el historial. La regla del plazo de aviso vive en
 * {@link Lote#estaEnPlazoDeAviso(LocalDate)}; el servicio solo coordina.
 */
@Service
@Transactional(readOnly = true)
public class VencimientoService {

    private final LoteRepository loteRepository;

    public VencimientoService(LoteRepository loteRepository) {
        this.loteRepository = loteRepository;
    }

    /** Lotes dentro del plazo de aviso, del vencimiento más cercano al más lejano. */
    public List<Lote> listarProximosAVencer() {
        return listarProximosAVencer(FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar sin depender del reloj. */
    public List<Lote> listarProximosAVencer(LocalDate hoy) {
        return loteRepository.listarConExistenciaYVencimiento().stream()
                .filter(lote -> lote.estaEnPlazoDeAviso(hoy))
                .sorted(Comparator.comparing(Lote::getFechaVencimiento))
                .toList();
    }
}
