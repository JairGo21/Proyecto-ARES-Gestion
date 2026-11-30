package ares.presentacion;

import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.servicio.VencimientoService;
import ares.utilidades.FechaHoraBogota;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

/**
 * Pantalla de lotes próximos a vencer (CU-01-HU-01) con las acciones de priorizar un lote y
 * registrar una baja (CU-01-HU-02).
 *
 * Regla de capas: el Controller solo llama al Service. Las reglas viven en Lote.
 * Permisos: SUPERVISOR y ADMINISTRADOR; el AUXILIAR ve un aviso, no un error.
 */
@Controller
@RequestMapping("/vencimientos")
public class VencimientoController {

    private static final String REDIRECCION = "redirect:/vencimientos";
    private static final String SIN_PERMISOS = "No tienes permisos para priorizar lotes ni registrar bajas. "
            + "Solo el supervisor y el administrador pueden hacerlo.";

    private final VencimientoService vencimientoService;
    private final SesionUsuario sesionUsuario;

    public VencimientoController(VencimientoService vencimientoService, SesionUsuario sesionUsuario) {
        this.vencimientoService = vencimientoService;
        this.sesionUsuario = sesionUsuario;
    }

    @GetMapping
    public String listar(HttpSession sesion, Model model) {
        boolean puedeConsultar = puedeConsultar(sesion);
        model.addAttribute("puedeConsultar", puedeConsultar);
        if (puedeConsultar) {
            LocalDate hoy = FechaHoraBogota.hoy();
            model.addAttribute("filas", vencimientoService.listarProximosAVencer(hoy).stream()
                    .map(lote -> FilaVencimiento.de(lote, hoy))
                    .toList());
        } else {
            model.addAttribute("filas", List.of());
        }
        return "vencimientos/lista";
    }

    @PostMapping("/{loteId}/priorizar")
    public String priorizar(@PathVariable Long loteId, HttpSession sesion, RedirectAttributes redirectAttributes) {
        if (!puedeConsultar(sesion)) {
            redirectAttributes.addFlashAttribute("error", SIN_PERMISOS);
            return REDIRECCION;
        }
        try {
            vencimientoService.priorizar(loteId);
            redirectAttributes.addFlashAttribute("mensajeExito", "Lote priorizado.");
        } catch (ReglaNegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return REDIRECCION;
    }

    @PostMapping("/{loteId}/baja")
    public String baja(@PathVariable Long loteId,
                       @RequestParam(required = false) Integer cantidad,
                       @RequestParam(required = false) String motivo,
                       HttpSession sesion,
                       RedirectAttributes redirectAttributes) {
        if (!puedeConsultar(sesion)) {
            redirectAttributes.addFlashAttribute("error", SIN_PERMISOS);
            return REDIRECCION;
        }
        if (cantidad == null) {
            redirectAttributes.addFlashAttribute("error", "Indica la cantidad de la baja.");
            return REDIRECCION;
        }
        try {
            vencimientoService.registrarBaja(loteId, cantidad, motivo, sesionUsuario.usuarioActualId(sesion));
            redirectAttributes.addFlashAttribute("mensajeExito", "Baja registrada.");
        } catch (ReglaNegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return REDIRECCION;
    }

    private boolean puedeConsultar(HttpSession sesion) {
        RolUsuario rol = sesionUsuario.usuarioActual(sesion).getRol();
        return rol == RolUsuario.ADMINISTRADOR || rol == RolUsuario.SUPERVISOR;
    }
}
