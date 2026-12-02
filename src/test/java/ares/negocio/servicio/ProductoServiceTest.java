package ares.negocio.servicio;

import ares.datos.memoria.AlertaRepositoryEnMemoria;
import ares.datos.memoria.DatosDePrueba;
import ares.datos.memoria.MovimientoRepositoryEnMemoria;
import ares.datos.memoria.ProductoRepositoryEnMemoria;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba unitaria de un servicio con un repositorio en memoria (sin Spring ni base de datos).
 */
class ProductoServiceTest {

    private ProductoRepositoryEnMemoria productoRepository;
    private MovimientoRepositoryEnMemoria movimientoRepository;
    private AlertaRepositoryEnMemoria alertaRepository;
    private ProductoService productoService;

    @BeforeEach
    void preparar() {
        productoRepository = new ProductoRepositoryEnMemoria();
        movimientoRepository = new MovimientoRepositoryEnMemoria();
        alertaRepository = new AlertaRepositoryEnMemoria();
        productoService = new ProductoService(productoRepository, movimientoRepository, alertaRepository);
    }

    @Test
    void listarInventario_sinProductos_devuelveListaVacia() {
        assertTrue(productoService.listarInventario().isEmpty());
    }

    @Test
    void listarInventario_devuelveLosProductosOrdenadosPorNombre() {
        productoRepository.guardar(new Producto("Leche entera 1 L", true, 12, 5));
        productoRepository.guardar(new Producto("Arroz 500 g", false, 10, 0));

        List<String> nombres = productoService.listarInventario().stream()
                .map(Producto::getNombre)
                .toList();

        assertEquals(List.of("Arroz 500 g", "Leche entera 1 L"), nombres);
    }

    @Test
    void registrarProducto_sinCoincidencias_guardaSinMinimoYConCeroDiasDeAviso() {
        ResultadoRegistroProducto resultado =
                productoService.registrarProducto("Avena 400 g", "  12345  ", false, false);

        assertEquals(ResultadoRegistroProducto.Estado.CREADO, resultado.estado());
        assertEquals("12345", resultado.producto().getCodigoBarras());
        assertNull(resultado.producto().getCantidadMinima());
        assertEquals(0, resultado.producto().getDiasAviso());
        assertEquals(1, productoRepository.todos().size());
    }

    @Test
    void registrarProducto_codigoExistente_devuelveElProductoSinCrearOtro() {
        Producto existente = productoRepository.guardar(
                new Producto("Leche entera 1 L", "12345", true, null, 0));

        ResultadoRegistroProducto resultado =
                productoService.registrarProducto("Leche entera 1 L", "12345", true, true);

        assertEquals(ResultadoRegistroProducto.Estado.CODIGO_YA_REGISTRADO, resultado.estado());
        assertSame(existente, resultado.producto());
        assertEquals(1, productoRepository.todos().size());
    }

    @Test
    void registrarProducto_nombreExistente_solicitaConfirmacionAntesDeCrear() {
        Producto existente = productoRepository.guardar(
                new Producto("Leche entera", "111", true, null, 0));

        ResultadoRegistroProducto resultado =
                productoService.registrarProducto("Leche entera", "222", true, false);

        assertEquals(ResultadoRegistroProducto.Estado.CONFIRMAR_OTRA_PRESENTACION, resultado.estado());
        assertEquals(List.of(existente), resultado.coincidencias());
        assertEquals(1, productoRepository.todos().size());
    }

    @Test
    void registrarProducto_nombreExistenteConfirmado_guardaOtraPresentacion() {
        productoRepository.guardar(new Producto("Leche entera", "111", true, null, 0));

        ResultadoRegistroProducto resultado =
                productoService.registrarProducto("Leche entera", "222", true, true);

        assertEquals(ResultadoRegistroProducto.Estado.CREADO, resultado.estado());
        assertEquals(2, productoRepository.todos().size());
    }

    @Test
    void registrarProducto_sinCodigoYNombreExistente_requiereConfirmacion() {
        productoRepository.guardar(new Producto("Leche entera", true, null, 0));

        ResultadoRegistroProducto resultado =
                productoService.registrarProducto("Leche entera", null, true, false);

        assertEquals(ResultadoRegistroProducto.Estado.CONFIRMAR_OTRA_PRESENTACION, resultado.estado());
        assertEquals(1, productoRepository.todos().size());
    }

    @Test
    void definirCantidadMinima_sinConsumoReciente_guardaEIndicaSinConsumo() {
        productoRepository.guardar(new Producto("Jabón de barra", false, null, 0));

        ResultadoDefinirMinimo resultado = productoService.definirCantidadMinima(1L, 6, false);

        assertEquals(ResultadoDefinirMinimo.Estado.GUARDADO, resultado.estado());
        assertTrue(resultado.sinConsumoReciente());
        assertEquals(6, resultado.producto().getCantidadMinima());
    }

    @Test
    void definirCantidadMinima_valorInvalido_rechazaYConservaAnterior() {
        Producto arroz = productoRepository.guardar(new Producto("Arroz 500 g", false, 10, 0));

        assertThrows(ReglaNegocioException.class,
                () -> productoService.definirCantidadMinima(1L, 0, false));
        assertEquals(10, arroz.getCantidadMinima());
    }

    // ---------- CU-08-HU-02: criterio 4 — el consumo reciente ignora ventas anuladas

    @Test
    void calcularConsumoReciente_ignoraLasVentasAnuladas() {
        // El método recorta la ventana desde FechaHoraBogota.ahora(), así que las fechas
        // de los movimientos son relativas al instante real (dentro de los últimos 30 días).
        Producto cafe = productoRepository.guardar(new Producto("Café 250 g", false, 5, 0));
        Lote lote = new Lote(cafe, 50, null);
        Usuario admin = new Usuario("Admin", "admin", RolUsuario.ADMINISTRADOR, "hash");

        // Venta vigente dentro de la ventana
        lote.descontarExistencias(10);
        movimientoRepository.guardar(
                new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 10, lote, admin));

        // Venta anulada dentro de la ventana (el movimiento queda marcado antes de guardarlo)
        lote.descontarExistencias(7);
        MovimientoInventario anulada = new MovimientoInventario(
                TipoMovimiento.SALIDA_VENTA, 7, lote, admin);
        lote.reponerExistencias(7);   // simular que ya fue anulada (reponer el lote manualmente)
        anulada.anular("Error", admin);
        movimientoRepository.guardar(anulada);

        int consumo = productoService.calcularConsumoReciente(cafe.getId());

        assertEquals(10, consumo, "Solo debe contar la venta vigente");
    }
}
