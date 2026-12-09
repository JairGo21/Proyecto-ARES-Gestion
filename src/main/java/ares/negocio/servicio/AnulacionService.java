package ares.negocio.servicio;

import ares.datos.AlertaRepository;
import ares.datos.LoteRepository;
import ares.datos.MovimientoRepository;
import ares.datos.UsuarioRepository;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.Usuario;
import ares.utilidades.FechaHoraBogota;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * CU-08-HU-01: anular un movimiento de inventario registrado por error.
 * La regla vive en {@link MovimientoInventario#anular}; este servicio solo busca, coordina y guarda.
 * El movimiento original no se elimina y no se crea ningún contra-movimiento.
 */
@Service
public class AnulacionService {

    private final MovimientoRepository movimientoRepository;
    private final LoteRepository loteRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlertaRepository alertaRepository;

    public AnulacionService(MovimientoRepository movimientoRepository,
                            LoteRepository loteRepository,
                            UsuarioRepository usuarioRepository,
                            AlertaRepository alertaRepository) {
        this.movimientoRepository = movimientoRepository;
        this.loteRepository = loteRepository;
        this.usuarioRepository = usuarioRepository;
        this.alertaRepository = alertaRepository;
    }

    /** Movimientos del producto, del más reciente al más antiguo; con fecha, solo los de ese día. */
    @Transactional(readOnly = true)
    public List<MovimientoInventario> buscar(Long productoId, LocalDate fecha) {
        if (productoId == null) {
            return List.of();
        }
        if (fecha == null) {
            return movimientoRepository.listarPorProducto(productoId);
        }
        return movimientoRepository.buscarPorProductoYFecha(productoId, fecha);
    }

    /** El movimiento con sus datos, para mostrarlo antes de anular. */
    @Transactional(readOnly = true)
    public MovimientoInventario obtener(Long movimientoId) {
        if (movimientoId == null) {
            throw new ReglaNegocioException("El movimiento seleccionado no existe.");
        }
        return movimientoRepository.buscarPorId(movimientoId)
                .orElseThrow(() -> new ReglaNegocioException("El movimiento seleccionado no existe."));
    }

    /** Anula el movimiento y revierte su efecto en el lote. Si algo falla, no se guarda nada. */
    @Transactional
    public void anular(Long movimientoId, String motivo, Long usuarioId) {
        anular(movimientoId, motivo, usuarioId, FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar sin depender del reloj. */
    @Transactional
    public void anular(Long movimientoId, String motivo, Long usuarioId, LocalDate hoy) {
        MovimientoInventario movimiento = obtener(movimientoId);
        Usuario usuario = buscarUsuario(usuarioId);
        movimiento.anular(motivo, usuario);
        Lote lote = movimiento.getLote();
        loteRepository.guardar(lote);
        movimientoRepository.guardar(movimiento);
        reevaluarAlertas(lote, hoy);
    }

    /** Punto de extensión: el cuerpo lo escribe CU-08-HU-02. */
    private void reevaluarAlertas(Lote lote, LocalDate hoy) {
        // CU-08-HU-02, criterio 3
        lote.evaluarAlertaVencimiento(hoy).ifPresent(alertaRepository::guardar);
    }

    private Usuario buscarUsuario(Long usuarioId) {
        if (usuarioId == null) {
            throw new ReglaNegocioException("El usuario no existe.");
        }
        return usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new ReglaNegocioException("El usuario no existe."));
    }
}
