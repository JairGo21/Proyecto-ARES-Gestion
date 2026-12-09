package ares.presentacion;

import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.TipoMovimiento;

import java.time.LocalDateTime;

/** Proyección de solo lectura de un movimiento para la línea de actividad del inicio. */
public record FilaActividadReciente(Long movimientoId,
                                    String producto,
                                    String tipo,
                                    String claseTipo,
                                    int cantidad,
                                    LocalDateTime fecha,
                                    boolean anulado) {

    public static FilaActividadReciente de(MovimientoInventario movimiento) {
        TipoMovimiento tipo = movimiento.getTipo();
        String etiqueta;
        String clase;
        switch (tipo) {
            case ENTRADA -> { etiqueta = "Entrada"; clase = "entrada"; }
            case SALIDA_VENTA -> { etiqueta = "Salida por venta"; clase = "salida"; }
            case BAJA_VENCIMIENTO -> { etiqueta = "Baja por vencimiento"; clase = "baja"; }
            case BAJA_DANO -> { etiqueta = "Baja por daño"; clase = "baja"; }
            case BAJA_OTRO -> { etiqueta = "Otra baja"; clase = "baja"; }
            case ANULACION -> { etiqueta = "Anulación"; clase = "anulacion"; }
            default -> { etiqueta = tipo.name(); clase = "neutro"; }
        }
        return new FilaActividadReciente(
                movimiento.getId(),
                movimiento.getProducto().getNombre(),
                etiqueta,
                clase,
                movimiento.getCantidad(),
                movimiento.getFecha(),
                movimiento.isAnulado()
        );
    }
}
