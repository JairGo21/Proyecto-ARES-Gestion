package ares.negocio.servicio;

import ares.datos.MovimientoRepository;
import ares.datos.ProductoRepository;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Prepara datos de consulta para el centro de operaciones del inicio.
 * No ejecuta operaciones de inventario ni modifica entidades.
 */
@Service
@Transactional(readOnly = true)
public class ResumenInicioService {

    private static final int LIMITE_LISTAS = 5;
    private static final int LIMITE_MOVIMIENTOS = 6;

    private final ProductoRepository productoRepository;
    private final MovimientoRepository movimientoRepository;

    public ResumenInicioService(ProductoRepository productoRepository,
                                MovimientoRepository movimientoRepository) {
        this.productoRepository = productoRepository;
        this.movimientoRepository = movimientoRepository;
    }

    public ResumenInicio consultar() {
        List<Producto> inventario = productoRepository.listarActivos();

        List<Producto> agotados = inventario.stream()
                .filter(producto -> producto.getStockActual() <= 0)
                .sorted(Comparator.comparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<Producto> bajoMinimo = inventario.stream()
                .filter(producto -> producto.getStockActual() > 0)
                .filter(Producto::tieneStockBajo)
                .sorted(Comparator.comparingInt(Producto::getStockActual)
                        .thenComparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<MovimientoInventario> recientes = movimientoRepository.listarRecientes(LIMITE_MOVIMIENTOS);

        return new ResumenInicio(
                inventario.size(),
                agotados.size(),
                bajoMinimo.size(),
                limitar(agotados),
                limitar(bajoMinimo),
                recientes
        );
    }

    private List<Producto> limitar(List<Producto> productos) {
        return productos.stream().limit(LIMITE_LISTAS).toList();
    }

    public record ResumenInicio(int totalProductos,
                                int totalProductosAgotados,
                                int totalProductosBajoMinimo,
                                List<Producto> productosAgotados,
                                List<Producto> productosBajoMinimo,
                                List<MovimientoInventario> movimientosRecientes) {
        public ResumenInicio {
            productosAgotados = List.copyOf(productosAgotados);
            productosBajoMinimo = List.copyOf(productosBajoMinimo);
            movimientosRecientes = List.copyOf(movimientosRecientes);
        }
    }
}
