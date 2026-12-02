package ares.negocio.dominio;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovimientoInventarioTest {

    private final Usuario auxiliar = new Usuario("Auxiliar de tienda", "auxiliar", RolUsuario.AUXILIAR, "hash");
    private final Producto arroz = new Producto("Arroz 500 g", false, 10, 0);
    private final Lote lote = new Lote(arroz, 30, null);
    private final Usuario administrador = new Usuario("Freddy Herrera", "freddy", RolUsuario.ADMINISTRADOR, "hash");

    @Test
    void crear_entradaValida_guardaDatosYFecha() {
        MovimientoInventario movimiento = new MovimientoInventario(TipoMovimiento.ENTRADA, 30, lote, auxiliar);

        assertEquals(TipoMovimiento.ENTRADA, movimiento.getTipo());
        assertEquals(30, movimiento.getCantidad());
        assertSame(arroz, movimiento.getProducto());
        assertNotNull(movimiento.getFecha());
    }

    @Test
    void crear_cantidadCero_rechaza() {
        assertThrows(ReglaNegocioException.class,
                () -> new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 0, lote, auxiliar));
    }

    @Test
    void crear_sinUsuario_rechaza() {
        assertThrows(ReglaNegocioException.class,
                () -> new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 2, lote, null));
    }

    @Test
    void crear_motivoEnBlanco_quedaSinMotivo() {
        MovimientoInventario movimiento =
                new MovimientoInventario(TipoMovimiento.BAJA_DANO, 1, lote, auxiliar, "   ");

        assertNull(movimiento.getMotivo());
    }

    // ---------- CU-08-HU-01: anular

    private MovimientoInventario salidaDe(Lote loteAfectado, TipoMovimiento tipo, int cantidad) {
        loteAfectado.descontarExistencias(cantidad);
        return new MovimientoInventario(tipo, cantidad, loteAfectado, auxiliar);
    }

    @Test
    void crear_nuevoMovimiento_quedaVigenteYSinDatosDeAnulacion() {
        MovimientoInventario movimiento = new MovimientoInventario(TipoMovimiento.ENTRADA, 30, lote, auxiliar);

        assertFalse(movimiento.isAnulado());
        assertTrue(movimiento.estaVigente());
        assertNull(movimiento.getMotivoAnulacion());
        assertNull(movimiento.getFechaAnulacion());
        assertNull(movimiento.getUsuarioAnulacion());
    }

    @Test
    void anular_salidaValida_marcaGuardaMotivoFechaYResponsableYRepone() {
        MovimientoInventario salida = salidaDe(lote, TipoMovimiento.SALIDA_VENTA, 5);

        salida.anular("  Se digitó dos veces  ", administrador);

        assertTrue(salida.isAnulado());
        assertFalse(salida.estaVigente());
        assertEquals("Se digitó dos veces", salida.getMotivoAnulacion());
        assertNotNull(salida.getFechaAnulacion());
        assertSame(administrador, salida.getUsuarioAnulacion());
        assertEquals(30, lote.getCantidadDisponible());
    }

    @Test
    void anular_entradaSinConsumir_descuentaDelLote() {
        MovimientoInventario entrada = new MovimientoInventario(TipoMovimiento.ENTRADA, 30, lote, auxiliar);

        entrada.anular("Entrada registrada por error", administrador);

        assertTrue(entrada.isAnulado());
        assertEquals(0, lote.getCantidadDisponible());
    }

    @Test
    void anular_cadaTipoDeSalidaYBaja_reponeLaCantidadEnElLote() {
        for (TipoMovimiento tipo : List.of(TipoMovimiento.SALIDA_VENTA, TipoMovimiento.BAJA_VENCIMIENTO,
                TipoMovimiento.BAJA_DANO, TipoMovimiento.BAJA_OTRO)) {
            Lote otroLote = new Lote(arroz, 10, null);
            MovimientoInventario movimiento = salidaDe(otroLote, tipo, 4);

            movimiento.anular("Registrado por error", administrador);

            assertEquals(10, otroLote.getCantidadDisponible(), "Tipo: " + tipo);
        }
    }

    @Test
    void anular_entradaYaConsumida_rechazaYNoMarcaNiCambiaElLote() {
        MovimientoInventario entrada = new MovimientoInventario(TipoMovimiento.ENTRADA, 30, lote, auxiliar);
        lote.descontarExistencias(10);

        assertThrows(ReglaNegocioException.class, () -> entrada.anular("Error", administrador));

        assertFalse(entrada.isAnulado());
        assertNull(entrada.getMotivoAnulacion());
        assertNull(entrada.getFechaAnulacion());
        assertNull(entrada.getUsuarioAnulacion());
        assertEquals(20, lote.getCantidadDisponible());
    }

    @Test
    void anular_motivoVacioONulo_rechazaYNoCambiaNada() {
        MovimientoInventario salida = salidaDe(lote, TipoMovimiento.SALIDA_VENTA, 5);

        assertThrows(ReglaNegocioException.class, () -> salida.anular(null, administrador));
        assertThrows(ReglaNegocioException.class, () -> salida.anular("   ", administrador));

        assertFalse(salida.isAnulado());
        assertEquals(25, lote.getCantidadDisponible());
    }

    @Test
    void anular_motivoMasLargoQueLaColumna_rechaza() {
        MovimientoInventario salida = salidaDe(lote, TipoMovimiento.SALIDA_VENTA, 5);

        assertThrows(ReglaNegocioException.class, () -> salida.anular("x".repeat(256), administrador));

        assertFalse(salida.isAnulado());
        assertEquals(25, lote.getCantidadDisponible());
    }

    @Test
    void anular_sinResponsable_rechazaYNoCambiaNada() {
        MovimientoInventario salida = salidaDe(lote, TipoMovimiento.SALIDA_VENTA, 5);

        assertThrows(ReglaNegocioException.class, () -> salida.anular("Error", null));

        assertFalse(salida.isAnulado());
        assertEquals(25, lote.getCantidadDisponible());
    }

    @Test
    void anular_unMovimientoYaAnulado_seRechazaYNoRepone() {
        MovimientoInventario salida = salidaDe(lote, TipoMovimiento.SALIDA_VENTA, 5);
        salida.anular("Primera anulación", administrador);

        assertThrows(ReglaNegocioException.class, () -> salida.anular("Segunda anulación", administrador));

        assertEquals("Primera anulación", salida.getMotivoAnulacion());
        assertEquals(30, lote.getCantidadDisponible());
    }
}
