package ares.presentacion;

import ares.negocio.dominio.RolUsuario;
import ares.negocio.servicio.VencimientoService;
import ares.utilidades.FechaHoraBogota;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.List;

/**
 * Pantalla de lotes próximos a vencer (CU-01-HU-01).
 *
 * Regla de capas: el Controller solo llama al Service. La regla del plazo de aviso vive en
 * Lote. Permisos: SUPERVISOR y ADMINISTRADOR; el AUXILIAR ve un aviso, no un error.
 */
@Controller
@RequestMapping("/vencimientos")
public class VencimientoController {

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

    private boolean puedeConsultar(HttpSession sesion) {
        RolUsuario rol = sesionUsuario.usuarioActual(sesion).getRol();
        return rol == RolUsuario.ADMINISTRADOR || rol == RolUsuario.SUPERVISOR;
    }
}
