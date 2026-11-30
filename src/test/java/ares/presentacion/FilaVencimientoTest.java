package ares.presentacion;

import ares.negocio.dominio.Lote;
import ares.negocio.dominio.Producto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilaVencimientoTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);

    private FilaVencimiento filaCon(int diasRestantes) {
        return new FilaVencimiento(1L, "Leche entera 1 L", HOY.plusDays(diasRestantes), diasRestantes, 8);
    }

    @Test
    void etiquetaDias_vencidoHaceVariosDias() {
        assertEquals("Vencido hace 2 días", filaCon(-2).etiquetaDias());
    }

    @Test
    void etiquetaDias_vencidoHaceUnDia_vaEnSingular() {
        assertEquals("Vencido hace 1 día", filaCon(-1).etiquetaDias());
    }

    @Test
    void etiquetaDias_venceHoy() {
        assertEquals("Vence hoy", filaCon(0).etiquetaDias());
    }

    @Test
    void etiquetaDias_unDiaYVariosDias() {
        assertEquals("1 día", filaCon(1).etiquetaDias());
        assertEquals("3 días", filaCon(3).etiquetaDias());
    }

    @Test
    void vencido_soloConDiasNegativos() {
        assertTrue(filaCon(-1).vencido());
        assertFalse(filaCon(0).vencido());
        assertFalse(filaCon(4).vencido());
    }

    @Test
    void de_copiaLosDatosDelLote() {
        Lote lote = new Lote(new Producto("Pan tajado 500 g", true, 5, 2), 6, HOY.plusDays(1));

        FilaVencimiento fila = FilaVencimiento.de(lote, HOY);

        assertEquals("Pan tajado 500 g", fila.producto());
        assertEquals(HOY.plusDays(1), fila.fechaVencimiento());
        assertEquals(1, fila.diasRestantes());
        assertEquals(6, fila.cantidad());
    }

    @Test
    void de_loteNoPriorizado_quedaSinPriorizar() {
        Lote lote = new Lote(new Producto("Pan tajado 500 g", true, 5, 2), 6, HOY.plusDays(1));

        assertFalse(FilaVencimiento.de(lote, HOY).priorizado());
    }

    @Test
    void de_lotePriorizado_copiaLaPrioridad() {
        Lote lote = new Lote(new Producto("Pan tajado 500 g", true, 5, 2), 6, HOY.plusDays(1));
        lote.priorizar();

        assertTrue(FilaVencimiento.de(lote, HOY).priorizado());
    }

    @Test
    void constructorDeCincoArgumentos_dejaLaFilaSinPriorizar() {
        FilaVencimiento fila = new FilaVencimiento(1L, "Leche entera 1 L", HOY.plusDays(3), 3, 8);

        assertFalse(fila.priorizado());
        assertEquals(8, fila.cantidad());
    }

    @Test
    void constructorCompleto_conservaLaPrioridad() {
        FilaVencimiento fila = new FilaVencimiento(1L, "Leche entera 1 L", HOY.plusDays(3), 3, 8, true);

        assertTrue(fila.priorizado());
    }
}
