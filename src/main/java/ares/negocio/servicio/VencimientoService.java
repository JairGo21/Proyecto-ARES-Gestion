package ares.negocio.servicio;

import ares.datos.AlertaRepository;
import ares.datos.LoteRepository;
import ares.datos.MovimientoRepository;
import ares.datos.UsuarioRepository;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import ares.utilidades.FechaHoraBogota;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * CU-01: lotes próximos a vencer. HU-01 consulta; HU-02 prioriza lotes y registra bajas por
 * vencimiento. Las reglas viven en {@link Lote} (plazo de aviso, priorizar, descontar y alertas);
 * el servicio solo coordina y guarda. La clase es de solo lectura; los métodos que escriben
 * declaran su propio {@code @Transactional} para anular ese modo.
 */
@Service
@Transactional(readOnly = true)
public class VencimientoService {

    private final LoteRepository loteRepository;
    private final MovimientoRepository movimientoRepository;
    private final AlertaRepository alertaRepository;
    private final UsuarioRepository usuarioRepository;

    public VencimientoService(LoteRepository loteRepository,
                              MovimientoRepository movimientoRepository,
                              AlertaRepository alertaRepository,
                              UsuarioRepository usuarioRepository) {
        this.loteRepository = loteRepository;
        this.movimientoRepository = movimientoRepository;
        this.alertaRepository = alertaRepository;
        this.usuarioRepository = usuarioRepository;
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

    /**
     * Marca el lote como priorizado para venderlo primero. Priorizar no atiende el lote: su alerta
     * de vencimiento sigue abierta.
     */
    @Transactional
    public void priorizar(Long loteId) {
        priorizar(loteId, FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar sin depender del reloj. */
    @Transactional
    public void priorizar(Long loteId, LocalDate hoy) {
        Lote lote = buscarLote(loteId);
        lote.priorizarParaVenta(hoy);
        lote.evaluarAlertaVencimiento(hoy).ifPresent(alertaRepository::guardar);
        loteRepository.guardar(lote);
    }

    /**
     * Registra la baja por vencimiento de una cantidad del lote: descuenta del stock y deja el
     * movimiento en el historial. El motivo es opcional. Si algo falla, no se guarda nada.
     */
    @Transactional
    public void registrarBaja(Long loteId, int cantidad, String motivo, Long usuarioId) {
        registrarBaja(loteId, cantidad, motivo, usuarioId, FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar sin depender del reloj. */
    @Transactional
    public void registrarBaja(Long loteId, int cantidad, String motivo, Long usuarioId, LocalDate hoy) {
        Lote lote = buscarLote(loteId);
        Usuario usuario = buscarUsuario(usuarioId);
        lote.descontarExistencias(cantidad);
        MovimientoInventario movimiento = new MovimientoInventario(
                TipoMovimiento.BAJA_VENCIMIENTO, cantidad, lote, usuario, motivo);
        loteRepository.guardar(lote);
        movimientoRepository.guardar(movimiento);
        lote.evaluarAlertaVencimiento(hoy).ifPresent(alertaRepository::guardar);
    }

    private Lote buscarLote(Long loteId) {
        if (loteId == null) {
            throw new ReglaNegocioException("El lote seleccionado no existe.");
        }
        return loteRepository.buscarPorId(loteId)
                .orElseThrow(() -> new ReglaNegocioException("El lote seleccionado no existe."));
    }

    private Usuario buscarUsuario(Long usuarioId) {
        if (usuarioId == null) {
            throw new ReglaNegocioException("El usuario no existe.");
        }
        return usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new ReglaNegocioException("El usuario no existe."));
    }
}
