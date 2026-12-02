package ares.presentacion;

import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.servicio.AnulacionService;
import ares.negocio.servicio.MovimientoService;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/**
 * Historial de movimientos: a donde se llega después de registrar una entrada (CU-03).
 * CU-08-HU-01: filtrar por fecha y anular un movimiento; la anulación es solo del ADMINISTRADOR.
 */
@Controller
@RequestMapping("/movimientos")
public class MovimientoController {

    private static final String VISTA_ANULAR = "movimientos/anular";

    private final MovimientoService movimientoService;
    private final AnulacionService anulacionService;
    private final SesionUsuario sesionUsuario;

    public MovimientoController(MovimientoService movimientoService,
                                AnulacionService anulacionService,
                                SesionUsuario sesionUsuario) {
        this.movimientoService = movimientoService;
        this.anulacionService = anulacionService;
        this.sesionUsuario = sesionUsuario;
    }

    @GetMapping
    public String verHistorial(@RequestParam(required = false) Long productoId,
                               @RequestParam(required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                               HttpSession sesion,
                               Model model) {
        model.addAttribute("productos", movimientoService.listarProductos());
        model.addAttribute("productoId", productoId);
        model.addAttribute("fecha", fecha);
        model.addAttribute("puedeAnular", puedeAnular(sesion));
        if (productoId != null) {
            try {
                var historial = movimientoService.historialDeProducto(productoId);
                model.addAttribute("producto", historial.producto());
                model.addAttribute("movimientos", fecha == null
                        ? historial.movimientos()
                        : anulacionService.buscar(productoId, fecha));
            } catch (ReglaNegocioException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return "movimientos/historial";
    }

    @GetMapping("/{id}/anular")
    public String formularioAnular(@PathVariable Long id, HttpSession sesion, Model model) {
        boolean puedeAnular = puedeAnular(sesion);
        model.addAttribute("puedeAnular", puedeAnular);
        if (puedeAnular) {
            try {
                model.addAttribute("movimiento", anulacionService.obtener(id));
            } catch (ReglaNegocioException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return VISTA_ANULAR;
    }

    @PostMapping("/{id}/anular")
    public String anular(@PathVariable Long id,
                         @RequestParam(required = false) String motivo,
                         HttpSession sesion,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        boolean puedeAnular = puedeAnular(sesion);
        model.addAttribute("puedeAnular", puedeAnular);
        if (!puedeAnular) {
            return VISTA_ANULAR;
        }
        MovimientoInventario movimiento;
        try {
            movimiento = anulacionService.obtener(id);
        } catch (ReglaNegocioException e) {
            model.addAttribute("error", e.getMessage());
            return VISTA_ANULAR;
        }
        try {
            anulacionService.anular(id, motivo, sesionUsuario.usuarioActualId(sesion));
        } catch (ReglaNegocioException e) {
            model.addAttribute("movimiento", movimiento);
            model.addAttribute("motivo", motivo);
            model.addAttribute("error", e.getMessage());
            return VISTA_ANULAR;
        }
        redirectAttributes.addFlashAttribute("mensajeExito", "Movimiento anulado.");
        return "redirect:/movimientos?productoId=" + movimiento.getProducto().getId();
    }

    private boolean puedeAnular(HttpSession sesion) {
        return sesionUsuario.usuarioActual(sesion).getRol() == RolUsuario.ADMINISTRADOR;
    }
}
