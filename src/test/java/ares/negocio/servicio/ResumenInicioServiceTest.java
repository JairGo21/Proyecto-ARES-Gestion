package ares.negocio.servicio;

import ares.datos.memoria.MovimientoRepositoryEnMemoria;
import ares.datos.memoria.ProductoRepositoryEnMemoria;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.Producto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumenInicioServiceTest {

    private ProductoRepositoryEnMemoria productos;
    private MovimientoRepositoryEnMemoria movimientos;
    private ResumenInicioService service;

    @BeforeEach
    void preparar() {
        productos = new ProductoRepositoryEnMemoria();
        movimientos = new MovimientoRepositoryEnMemoria();
        service = new ResumenInicioService(productos, movimientos);
    }

    @Test
    void consultar_distingueAgotadosDeProductosConStockBajo() {
        productos.guardar(new Producto("Producto agotado", false, 5, 0));

        Producto bajo = productos.guardar(new Producto("Producto bajo", false, 10, 0));
        new Lote(bajo, 3, null);

        Producto normal = productos.guardar(new Producto("Producto disponible", false, 2, 0));
        new Lote(normal, 8, null);

        var resumen = service.consultar();

        assertEquals(3, resumen.totalProductos());
        assertEquals(1, resumen.totalProductosAgotados());
        assertEquals(1, resumen.totalProductosBajoMinimo());
        assertEquals("Producto agotado", resumen.productosAgotados().getFirst().getNombre());
        assertEquals("Producto bajo", resumen.productosBajoMinimo().getFirst().getNombre());
    }

    @Test
    void consultar_sinProductos_devuelveResumenVacio() {
        var resumen = service.consultar();

        assertEquals(0, resumen.totalProductos());
        assertEquals(0, resumen.totalProductosAgotados());
        assertEquals(0, resumen.totalProductosBajoMinimo());
        assertTrue(resumen.productosAgotados().isEmpty());
        assertTrue(resumen.productosBajoMinimo().isEmpty());
        assertTrue(resumen.movimientosRecientes().isEmpty());
    }
}
