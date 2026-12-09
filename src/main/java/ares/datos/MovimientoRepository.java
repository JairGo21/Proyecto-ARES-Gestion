package ares.datos;

import ares.negocio.dominio.MovimientoInventario;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MovimientoRepository {

    MovimientoInventario guardar(MovimientoInventario movimiento);



    /** Movimientos más recientes del inventario completo, ordenados del más nuevo al más antiguo. */
    List<MovimientoInventario> listarRecientes(int limite);

    /** Historial de un producto, del más reciente al más antiguo (CU-02, CU-03, CU-04). */
    List<MovimientoInventario> listarPorProducto(Long productoId);

    /** CU-08: un movimiento con su lote, el producto del lote y su usuario ya cargados. */
    Optional<MovimientoInventario> buscarPorId(Long id);

    /** CU-08: movimientos del producto cuya fecha (día de Bogotá) es la indicada, del más reciente al más antiguo. */
    default List<MovimientoInventario> buscarPorProductoYFecha(Long productoId, LocalDate fecha) {
        return listarPorProducto(productoId).stream()
                .filter(m -> m.getFecha().toLocalDate().equals(fecha))
                .toList();
    }

    /** Solo ventas dentro del rango: inicio inclusivo y fin exclusivo.
     * La implementacion por defecto mantiene compatibles los repositorios en memoria.
     * En produccion JPA sobreescribe este metodo con una consulta a H2.
     * CU-08-HU-02: excluye los movimientos anulados.
     */
    default List<MovimientoInventario> listarVentasPorProductoEnRango(
            Long productoId, LocalDateTime desde, LocalDateTime hastaExclusive) {
        return listarPorProducto(productoId).stream()
                .filter(m -> m.getTipo() == ares.negocio.dominio.TipoMovimiento.SALIDA_VENTA)
                .filter(ares.negocio.dominio.MovimientoInventario::estaVigente)
                .filter(m -> !m.getFecha().isBefore(desde) && m.getFecha().isBefore(hastaExclusive))
                .toList();
    }
}
