package ares.presentacion;

import ares.negocio.dominio.Lote;

import java.time.LocalDate;

/** Una fila de la pantalla de lotes próximos a vencer (CU-01). */
public record FilaVencimiento(Long loteId,
                              String producto,
                              LocalDate fechaVencimiento,
                              int diasRestantes,
                              int cantidad) {

    public static FilaVencimiento de(Lote lote, LocalDate hoy) {
        return new FilaVencimiento(
                lote.getId(),
                lote.getProducto().getNombre(),
                lote.getFechaVencimiento(),
                lote.getDiasRestantes(hoy),
                lote.getCantidadDisponible());
    }

    public boolean vencido() {
        return diasRestantes < 0;
    }

    /** Texto para la columna "Días restantes": "Vencido hace 2 días", "Vence hoy", "1 día", "3 días". */
    public String etiquetaDias() {
        if (diasRestantes < 0) {
            int dias = -diasRestantes;
            return "Vencido hace " + dias + (dias == 1 ? " día" : " días");
        }
        if (diasRestantes == 0) {
            return "Vence hoy";
        }
        return diasRestantes + (diasRestantes == 1 ? " día" : " días");
    }
}
