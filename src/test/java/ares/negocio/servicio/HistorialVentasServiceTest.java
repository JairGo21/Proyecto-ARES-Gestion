package ares.negocio.servicio;

import ares.datos.memoria.DatosDePrueba;
import ares.datos.memoria.MovimientoRepositoryEnMemoria;
import ares.datos.memoria.ProductoRepositoryEnMemoria;
import ares.datos.memoria.TemporadaAltaRepositoryEnMemoria;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistorialVentasServiceTest {

    // ---------- tests estáticos de utilidades (sin Spring, sin estado)

    @Test
    void semanasEmpiezanEnLunes() {
        assertEquals(LocalDate.of(2026, 11, 9),
                HistorialVentasService.lunesDe(LocalDate.of(2026, 11, 15)));
    }

    @Test
    void semanaIncluyeDiaQuince() {
        assertTrue(HistorialVentasService.esSemanaQuincena(LocalDate.of(2026, 11, 9)));
        assertFalse(HistorialVentasService.esSemanaQuincena(LocalDate.of(2026, 11, 16)));
    }

    @Test
    void finDeMesIncluidoYFebreroBisiesto() {
        assertTrue(HistorialVentasService.esSemanaQuincena(LocalDate.of(2024, 2, 26)));
        assertTrue(HistorialVentasService.esSemanaQuincena(LocalDate.of(2026, 11, 30)));
    }

    // ---------- CU-08-HU-02: criterio 4 — las ventas anuladas no suman en el historial

    private static final LocalDate LUNES = LocalDate.of(2026, 11, 16);  // semana normal

    private ProductoRepositoryEnMemoria productoRepository;
    private MovimientoRepositoryEnMemoria movimientoRepository;
    private TemporadaAltaRepositoryEnMemoria temporadaRepository;
    private HistorialVentasService servicio;

    @BeforeEach
    void preparar() {
        productoRepository = new ProductoRepositoryEnMemoria();
        movimientoRepository = new MovimientoRepositoryEnMemoria();
        temporadaRepository = new TemporadaAltaRepositoryEnMemoria();
        servicio = new HistorialVentasService(
                productoRepository, movimientoRepository, temporadaRepository);
    }

    @Test
    void consultar_ventaAnulada_noSumaEnSuSemana() {
        Producto cafe = productoRepository.guardar(new Producto("Café 250 g", false, 5, 0));
        Lote lote = new Lote(cafe, 50, null);
        Usuario admin = new Usuario("Admin", "admin", RolUsuario.ADMINISTRADOR, "hash");

        // Venta vigente el martes de la semana
        lote.descontarExistencias(10);
        MovimientoInventario vigente = new MovimientoInventario(
                TipoMovimiento.SALIDA_VENTA, 10, lote, admin);
        DatosDePrueba.asignarFecha(vigente, LUNES.plusDays(1).atTime(10, 0));
        movimientoRepository.guardar(vigente);

        // Venta anulada el miércoles de la misma semana
        lote.descontarExistencias(5);
        MovimientoInventario anulada = new MovimientoInventario(
                TipoMovimiento.SALIDA_VENTA, 5, lote, admin);
        DatosDePrueba.asignarFecha(anulada, LUNES.plusDays(2).atTime(10, 0));
        lote.reponerExistencias(5);
        anulada.anular("Error", admin);
        movimientoRepository.guardar(anulada);

        HistorialVentasService.Resultado resultado = servicio.consultar(
                cafe.getId(), LUNES, LUNES.plusDays(6));

        assertEquals(1, resultado.semanas().size());
        assertEquals(10, resultado.semanas().get(0).cantidad(),
                "Solo la venta vigente debe contar");
        assertEquals(10, resultado.total());
    }
}
