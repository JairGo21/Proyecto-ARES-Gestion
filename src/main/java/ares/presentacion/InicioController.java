package ares.presentacion;

import ares.negocio.dominio.RolUsuario;
import ares.negocio.servicio.ResumenInicioService;
import ares.negocio.servicio.VencimientoService;
import ares.utilidades.FechaHoraBogota;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class InicioController {

    private static final int LIMITE_VENCIMIENTOS = 5;

    private final ResumenInicioService resumenInicioService;
    private final VencimientoService vencimientoService;
    private final SesionUsuario sesionUsuario;

    public InicioController(ResumenInicioService resumenInicioService,
                            VencimientoService vencimientoService,
                            SesionUsuario sesionUsuario) {
        this.resumenInicioService = resumenInicioService;
        this.vencimientoService = vencimientoService;
        this.sesionUsuario = sesionUsuario;
    }

    @GetMapping("/")
    public String inicio(HttpSession sesion, Model model) {
        var resumen = resumenInicioService.consultar();
        model.addAttribute("resumen", resumen);
        model.addAttribute("fechaHoy", FechaHoraBogota.hoy());
        model.addAttribute("actividadReciente", resumen.movimientosRecientes().stream()
                .map(FilaActividadReciente::de)
                .toList());

        RolUsuario rol = sesionUsuario.usuarioActual(sesion).getRol();
        boolean puedeConsultarVencimientos = rol == RolUsuario.ADMINISTRADOR
                || rol == RolUsuario.SUPERVISOR;
        model.addAttribute("puedeConsultarVencimientos", puedeConsultarVencimientos);

        if (puedeConsultarVencimientos) {
            var vencimientos = vencimientoService.listarProximosAVencer(FechaHoraBogota.hoy()).stream()
                    .map(lote -> FilaVencimiento.de(lote, FechaHoraBogota.hoy()))
                    .toList();
            model.addAttribute("totalLotesSeguimiento", vencimientos.size());
            model.addAttribute("lotesSeguimiento", vencimientos.stream()
                    .limit(LIMITE_VENCIMIENTOS)
                    .toList());
        } else {
            model.addAttribute("totalLotesSeguimiento", 0);
            model.addAttribute("lotesSeguimiento", List.of());
        }

        return "inicio";
    }
}
