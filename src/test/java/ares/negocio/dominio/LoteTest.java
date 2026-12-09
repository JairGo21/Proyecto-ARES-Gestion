package ares.negocio.dominio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias de las reglas de Lote. No usan Spring ni base de datos:
 * corren en milisegundos y documentan las reglas del negocio.
 * Nombre de cada prueba: queHace_cuando_resultadoEsperado.
 */
class LoteTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);

    private Producto leche;

    @BeforeEach
    void preparar() {
        leche = new Producto("Leche entera 1 L", true, 12, 5);
    }

    @Test
    void crearLote_conCantidadCero_rechaza() {
        assertThrows(ReglaNegocioException.class, () -> new Lote(leche, 0, HOY.plusDays(5)));
    }

    @Test
    void crearLote_quedaRegistradoEnSuProducto() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertEquals(1, leche.getLotes().size());
        assertEquals(lote, leche.getLotes().get(0));
    }

    @Test
    void descontarExistencias_cantidadValida_descuenta() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        lote.descontarExistencias(4);

        assertEquals(6, lote.getCantidadDisponible());
    }

    @Test
    void descontarExistencias_cero_rechaza() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertThrows(ReglaNegocioException.class, () -> lote.descontarExistencias(0));
    }

    @Test
    void descontarExistencias_negativa_rechaza() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertThrows(ReglaNegocioException.class, () -> lote.descontarExistencias(-3));
    }

    @Test
    void descontarExistencias_mayorQueLaDisponible_rechazaYNoCambiaNada() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertThrows(ReglaNegocioException.class, () -> lote.descontarExistencias(11));
        assertEquals(10, lote.getCantidadDisponible());
    }

    @Test
    void descontarExistencias_todoElLote_cierraSusAlertasAbiertas() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(2));
        Alerta alerta = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);

        lote.descontarExistencias(10);

        assertEquals(0, lote.getCantidadDisponible());
        assertEquals(EstadoAlerta.CERRADA, alerta.getEstado());
    }

    @Test
    void descontarExistencias_parcial_dejaLaAlertaAbierta() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(2));
        Alerta alerta = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);

        lote.descontarExistencias(3);

        assertTrue(alerta.estaAbierta());
    }

    @Test
    void estaVencido_fechaDeAyer_esVerdadero() {
        Lote lote = new Lote(leche, 5, HOY.minusDays(1));

        assertTrue(lote.estaVencido(HOY));
    }

    @Test
    void estaVencido_venceHoy_todaviaNoEstaVencido() {
        Lote lote = new Lote(leche, 5, HOY);

        assertFalse(lote.estaVencido(HOY));
    }

    @Test
    void estaVencido_sinFecha_esFalso() {
        Lote lote = new Lote(leche, 5, null);

        assertFalse(lote.estaVencido(HOY));
    }

    @Test
    void diasRestantes_venceEnTresDias_esTres() {
        Lote lote = new Lote(leche, 5, HOY.plusDays(3));

        assertEquals(3, lote.getDiasRestantes(HOY));
    }

    @Test
    void diasRestantes_sinFecha_esNulo() {
        Lote lote = new Lote(leche, 5, null);

        assertNull(lote.getDiasRestantes(HOY));
    }

    @Test
    void priorizar_marcaElLote() {
        Lote lote = new Lote(leche, 5, HOY.plusDays(3));

        lote.priorizar();

        assertTrue(lote.isPriorizado());
    }

    // ---------- CU-01: plazo de aviso (producto con 5 días de aviso)

    @Test
    void estaEnPlazoDeAviso_dentroDelPlazo_esVerdadero() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(3));

        assertTrue(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_justoEnElLimite_esVerdadero() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertTrue(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_unDiaFueraDelPlazo_esFalso() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(6));

        assertFalse(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_venceHoy_esVerdadero() {
        Lote lote = new Lote(leche, 10, HOY);

        assertTrue(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_yaVencidoConExistencias_esVerdadero() {
        Lote lote = new Lote(leche, 10, HOY.minusDays(2));

        assertTrue(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_sinExistencias_esFalso() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(2));
        lote.descontarExistencias(10);

        assertFalse(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_sinFechaDeVencimiento_esFalso() {
        Lote lote = new Lote(leche, 10, null);

        assertFalse(lote.estaEnPlazoDeAviso(HOY));
    }

    @Test
    void estaEnPlazoDeAviso_sinParametro_usaLaFechaDeHoyDeBogota() {
        Lote lote = new Lote(leche, 10, ares.utilidades.FechaHoraBogota.hoy().plusDays(1));

        assertTrue(lote.estaEnPlazoDeAviso());
    }

    // ---------- CU-01-HU-02: priorizar para la venta (producto con 5 días de aviso)

    @Test
    void priorizarParaVenta_loteVencido_rechazaYNoPriorizaElLote() {
        Lote lote = new Lote(leche, 5, HOY.minusDays(1));

        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> lote.priorizarParaVenta(HOY));

        assertEquals("El lote ya venció: no se puede vender. Regístralo como baja.", error.getMessage());
        assertFalse(lote.isPriorizado());
    }

    @Test
    void priorizarParaVenta_sinExistencias_rechazaYNoPriorizaElLote() {
        Lote lote = new Lote(leche, 5, HOY.plusDays(3));
        lote.descontarExistencias(5);

        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> lote.priorizarParaVenta(HOY));

        assertEquals("El lote no tiene existencias para priorizar.", error.getMessage());
        assertFalse(lote.isPriorizado());
    }

    @Test
    void priorizarParaVenta_loteEnPlazoConExistencias_loPriorizaSinTocarLaCantidad() {
        Lote lote = new Lote(leche, 5, HOY.plusDays(3));

        lote.priorizarParaVenta(HOY);

        assertTrue(lote.isPriorizado());
        assertEquals(5, lote.getCantidadDisponible());
    }

    @Test
    void priorizarParaVenta_venceHoy_todaviaSePuedePriorizar() {
        Lote lote = new Lote(leche, 5, HOY);

        lote.priorizarParaVenta(HOY);

        assertTrue(lote.isPriorizado());
    }

    @Test
    void priorizarParaVenta_dosVeces_esIdempotente() {
        Lote lote = new Lote(leche, 5, HOY.plusDays(3));

        lote.priorizarParaVenta(HOY);
        lote.priorizarParaVenta(HOY);

        assertTrue(lote.isPriorizado());
    }

    @Test
    void priorizarParaVenta_sinParametro_usaLaFechaDeHoyDeBogota() {
        Lote lote = new Lote(leche, 5, ares.utilidades.FechaHoraBogota.hoy().plusDays(3));

        lote.priorizarParaVenta();

        assertTrue(lote.isPriorizado());
    }

    // ---------- CU-01-HU-02: alertas de vencimiento (producto con 5 días de aviso)

    @Test
    void evaluarAlertaVencimiento_enPlazoSinAlertaPrevia_creaProximoAVencer() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(3));

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isPresent());
        assertEquals(TipoAlerta.PROXIMO_A_VENCER, nueva.get().getTipo());
        assertTrue(nueva.get().estaAbierta());
        assertSame(lote, nueva.get().getLote());
        assertEquals(1, lote.getAlertas().size());
    }

    @Test
    void evaluarAlertaVencimiento_yaTieneLaDelTipoCorrecto_devuelveVacioYNoDuplica() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(3));
        Alerta existente = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isEmpty());
        assertTrue(existente.estaAbierta());
        assertEquals(1, lote.getAlertas().size());
    }

    @Test
    void evaluarAlertaVencimiento_pasaDeProximoAVencido_cierraLaVieja_yCreaVencido() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(1));
        Alerta proximo = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY.plusDays(2));

        assertEquals(EstadoAlerta.CERRADA, proximo.getEstado());
        assertTrue(nueva.isPresent());
        assertEquals(TipoAlerta.VENCIDO, nueva.get().getTipo());
        assertTrue(nueva.get().estaAbierta());
    }

    @Test
    void evaluarAlertaVencimiento_yaVencidoConAlertaVencido_devuelveVacio() {
        Lote lote = new Lote(leche, 10, HOY.minusDays(1));
        Alerta vencido = Alerta.deVencimiento(TipoAlerta.VENCIDO, lote);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isEmpty());
        assertTrue(vencido.estaAbierta());
    }

    @Test
    void evaluarAlertaVencimiento_conAlertaDeOtroTipoYYaCorrecta_cierraSoloLaDeOtroTipo() {
        Lote lote = new Lote(leche, 10, HOY.minusDays(1));
        Alerta proximo = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);
        Alerta vencido = Alerta.deVencimiento(TipoAlerta.VENCIDO, lote);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isEmpty());
        assertEquals(EstadoAlerta.CERRADA, proximo.getEstado());
        assertTrue(vencido.estaAbierta());
    }

    @Test
    void evaluarAlertaVencimiento_saleDelPlazoDeAviso_cierraLaAlertaYNoCreaOtra() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(3));
        Alerta proximo = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY.minusDays(10));

        assertTrue(nueva.isEmpty());
        assertEquals(EstadoAlerta.CERRADA, proximo.getEstado());
        assertEquals(1, lote.getAlertas().size());
    }

    @Test
    void evaluarAlertaVencimiento_quedaEnCero_noQuedaNingunaAlertaAbierta() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(2));
        Alerta proximo = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);
        lote.descontarExistencias(10);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isEmpty());
        assertEquals(EstadoAlerta.CERRADA, proximo.getEstado());
        assertTrue(lote.getAlertas().stream().noneMatch(Alerta::estaAbierta));
    }

    @Test
    void evaluarAlertaVencimiento_sinFechaDeVencimiento_devuelveVacioYNoCreaAlertas() {
        Lote lote = new Lote(leche, 10, null);

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento(HOY);

        assertTrue(nueva.isEmpty());
        assertTrue(lote.getAlertas().isEmpty());
    }

    @Test
    void evaluarAlertaVencimiento_sinParametro_usaLaFechaDeHoyDeBogota() {
        Lote lote = new Lote(leche, 10, ares.utilidades.FechaHoraBogota.hoy().plusDays(2));

        Optional<Alerta> nueva = lote.evaluarAlertaVencimiento();

        assertTrue(nueva.isPresent());
        assertEquals(TipoAlerta.PROXIMO_A_VENCER, nueva.get().getTipo());
    }

    // ---------- CU-08-HU-01: reponer existencias

    @Test
    void reponerExistencias_cantidadValida_suma() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));
        lote.descontarExistencias(4);

        lote.reponerExistencias(4);

        assertEquals(10, lote.getCantidadDisponible());
    }

    @Test
    void reponerExistencias_cero_rechazaYNoCambiaNada() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertThrows(ReglaNegocioException.class, () -> lote.reponerExistencias(0));
        assertEquals(10, lote.getCantidadDisponible());
    }

    @Test
    void reponerExistencias_negativa_rechazaYNoCambiaNada() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(5));

        assertThrows(ReglaNegocioException.class, () -> lote.reponerExistencias(-2));
        assertEquals(10, lote.getCantidadDisponible());
    }

    @Test
    void reponerExistencias_noTocaLasAlertas() {
        Lote lote = new Lote(leche, 10, HOY.plusDays(2));
        Alerta alerta = Alerta.deVencimiento(TipoAlerta.PROXIMO_A_VENCER, lote);
        lote.descontarExistencias(10);
        assertEquals(EstadoAlerta.CERRADA, alerta.getEstado());

        lote.reponerExistencias(10);

        assertEquals(10, lote.getCantidadDisponible());
        assertEquals(EstadoAlerta.CERRADA, alerta.getEstado());
    }
}
