package ares.negocio.servicio;

import ares.datos.memoria.AlertaRepositoryEnMemoria;
import ares.datos.memoria.DatosDePrueba;
import ares.datos.memoria.LoteRepositoryEnMemoria;
import ares.datos.memoria.MovimientoRepositoryEnMemoria;
import ares.datos.memoria.UsuarioRepositoryEnMemoria;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CU-08-HU-01: anular un movimiento de inventario y buscarlo por producto y fecha.
 * No usa Spring ni base de datos: repositorios en memoria y una fecha fija.
 */
class AnulacionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);
    private static final Long PRODUCTO_ARROZ = 1L;
    private static final Long PRODUCTO_AVENA = 2L;

    private LoteRepositoryEnMemoria loteRepository;
    private MovimientoRepositoryEnMemoria movimientoRepository;
    private UsuarioRepositoryEnMemoria usuarioRepository;
    private AnulacionService servicio;

    private Usuario administrador;
    private Long administradorId;
    private Usuario auxiliar;
    private Lote loteArroz;
    private Lote loteAvena;
    private long siguienteIdMovimiento = 100;

    @BeforeEach
    void preparar() {
        loteRepository = new LoteRepositoryEnMemoria();
        movimientoRepository = new MovimientoRepositoryEnMemoria();
        usuarioRepository = new UsuarioRepositoryEnMemoria();
        servicio = new AnulacionService(movimientoRepository, loteRepository, usuarioRepository,
                new AlertaRepositoryEnMemoria());

        administrador = new Usuario("Freddy Herrera", "freddy", RolUsuario.ADMINISTRADOR, "hash");
        administradorId = usuarioRepository.agregar(administrador);
        auxiliar = new Usuario("Auxiliar de tienda", "auxiliar", RolUsuario.AUXILIAR, "hash");
        usuarioRepository.agregar(auxiliar);

        Producto arroz = new Producto("Arroz 500 g", false, 10, 0);
        Producto avena = new Producto("Avena 400 g", false, 4, 0);
        DatosDePrueba.asignarId(arroz, PRODUCTO_ARROZ);
        DatosDePrueba.asignarId(avena, PRODUCTO_AVENA);
        loteArroz = loteRepository.guardar(new Lote(arroz, 30, null));
        loteAvena = loteRepository.guardar(new Lote(avena, 15, null));
    }

    /** Registra un movimiento ya aplicado al lote, como lo dejaría el caso de uso original. */
    private MovimientoInventario registrar(TipoMovimiento tipo, int cantidad, Lote lote) {
        if (tipo != TipoMovimiento.ENTRADA) {
            lote.descontarExistencias(cantidad);
        }
        MovimientoInventario movimiento = new MovimientoInventario(tipo, cantidad, lote, auxiliar);
        DatosDePrueba.asignarId(movimiento, siguienteIdMovimiento++);
        return movimientoRepository.guardar(movimiento);
    }

    @Test
    void anular_unaSalida_reponeElLoteYMarcaElOriginal() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);
        assertEquals(25, loteArroz.getCantidadDisponible());

        servicio.anular(salida.getId(), "Se digitó dos veces", administradorId, HOY);

        assertEquals(30, loteArroz.getCantidadDisponible());
        assertTrue(salida.isAnulado());
        assertEquals("Se digitó dos veces", salida.getMotivoAnulacion());
        assertNotNull(salida.getFechaAnulacion());
        assertSame(administrador, salida.getUsuarioAnulacion());
    }

    @Test
    void anular_unaBaja_reponeElLote() {
        MovimientoInventario baja = registrar(TipoMovimiento.BAJA_DANO, 3, loteArroz);

        servicio.anular(baja.getId(), "Baja registrada por error", administradorId, HOY);

        assertEquals(30, loteArroz.getCantidadDisponible());
        assertTrue(baja.isAnulado());
    }

    @Test
    void anular_unaEntradaSinConsumir_descuentaDelLote() {
        MovimientoInventario entrada = registrar(TipoMovimiento.ENTRADA, 15, loteAvena);
        assertEquals(15, loteAvena.getCantidadDisponible());

        servicio.anular(entrada.getId(), "Entrada duplicada", administradorId, HOY);

        assertEquals(0, loteAvena.getCantidadDisponible());
        assertTrue(entrada.isAnulado());
    }

    @Test
    void anular_sinFechaExplicita_tambienFunciona() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);

        servicio.anular(salida.getId(), "Error", administradorId);

        assertTrue(salida.isAnulado());
        assertEquals(30, loteArroz.getCantidadDisponible());
    }

    @Test
    void anular_elOriginalNoSeBorraNiSeCreaUnContraMovimiento() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);

        servicio.anular(salida.getId(), "Error", administradorId, HOY);

        List<MovimientoInventario> todos = movimientoRepository.todos();
        assertEquals(1, todos.size());
        assertSame(salida, todos.get(0));
        assertTrue(todos.stream().noneMatch(m -> m.getTipo() == TipoMovimiento.ANULACION));
        assertEquals(List.of(salida), movimientoRepository.listarPorProducto(PRODUCTO_ARROZ));
    }

    @Test
    void anular_entradaYaConsumida_rechazaSinCambios() {
        MovimientoInventario entrada = registrar(TipoMovimiento.ENTRADA, 30, loteArroz);
        loteArroz.descontarExistencias(10);

        assertThrows(ReglaNegocioException.class,
                () -> servicio.anular(entrada.getId(), "Error", administradorId, HOY));

        assertFalse(entrada.isAnulado());
        assertEquals(20, loteArroz.getCantidadDisponible());
        assertEquals(1, movimientoRepository.todos().size());
    }

    @Test
    void anular_sinMotivo_rechazaSinCambios() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);

        assertThrows(ReglaNegocioException.class,
                () -> servicio.anular(salida.getId(), "  ", administradorId, HOY));

        assertFalse(salida.isAnulado());
        assertEquals(25, loteArroz.getCantidadDisponible());
    }

    @Test
    void anular_movimientoYaAnulado_rechazaYNoRepone() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);
        servicio.anular(salida.getId(), "Primera vez", administradorId, HOY);

        assertThrows(ReglaNegocioException.class,
                () -> servicio.anular(salida.getId(), "Segunda vez", administradorId, HOY));

        assertEquals(30, loteArroz.getCantidadDisponible());
        assertEquals("Primera vez", salida.getMotivoAnulacion());
    }

    @Test
    void anular_movimientoInexistente_rechaza() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.anular(9999L, "Error", administradorId, HOY));

        assertEquals("El movimiento seleccionado no existe.", error.getMessage());
    }

    @Test
    void anular_usuarioInexistente_rechazaSinCambios() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);

        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.anular(salida.getId(), "Error", 9999L, HOY));

        assertEquals("El usuario no existe.", error.getMessage());
        assertFalse(salida.isAnulado());
        assertEquals(25, loteArroz.getCantidadDisponible());
    }

    @Test
    void obtener_devuelveElMovimiento() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 5, loteArroz);

        assertSame(salida, servicio.obtener(salida.getId()));
    }

    @Test
    void obtener_inexistenteONulo_rechaza() {
        assertThrows(ReglaNegocioException.class, () -> servicio.obtener(9999L));
        assertThrows(ReglaNegocioException.class, () -> servicio.obtener(null));
    }

    @Test
    void buscar_porProductoYFecha_traeSoloLosDeEseDiaYEseProducto() {
        MovimientoInventario ayer = registrar(TipoMovimiento.SALIDA_VENTA, 2, loteArroz);
        MovimientoInventario hoyTemprano = registrar(TipoMovimiento.SALIDA_VENTA, 3, loteArroz);
        MovimientoInventario hoyTarde = registrar(TipoMovimiento.SALIDA_VENTA, 4, loteArroz);
        MovimientoInventario deOtroProducto = registrar(TipoMovimiento.SALIDA_VENTA, 1, loteAvena);
        DatosDePrueba.asignarFecha(ayer, HOY.minusDays(1).atTime(23, 59));
        DatosDePrueba.asignarFecha(hoyTemprano, HOY.atStartOfDay());
        DatosDePrueba.asignarFecha(hoyTarde, HOY.atTime(23, 59));
        DatosDePrueba.asignarFecha(deOtroProducto, HOY.atTime(10, 0));

        List<MovimientoInventario> encontrados = servicio.buscar(PRODUCTO_ARROZ, HOY);

        assertEquals(List.of(hoyTarde, hoyTemprano), encontrados);
    }

    @Test
    void buscar_fechaSinMovimientos_devuelveListaVacia() {
        MovimientoInventario salida = registrar(TipoMovimiento.SALIDA_VENTA, 2, loteArroz);
        DatosDePrueba.asignarFecha(salida, LocalDateTime.of(2026, 11, 1, 9, 0));

        assertTrue(servicio.buscar(PRODUCTO_ARROZ, HOY).isEmpty());
    }

    @Test
    void buscar_sinFecha_traeTodoElHistorialDelProductoIncluidosLosAnulados() {
        MovimientoInventario primero = registrar(TipoMovimiento.SALIDA_VENTA, 2, loteArroz);
        MovimientoInventario segundo = registrar(TipoMovimiento.SALIDA_VENTA, 3, loteArroz);
        DatosDePrueba.asignarFecha(primero, HOY.minusDays(2).atTime(9, 0));
        DatosDePrueba.asignarFecha(segundo, HOY.atTime(9, 0));
        servicio.anular(primero.getId(), "Error", administradorId, HOY);

        List<MovimientoInventario> historial = servicio.buscar(PRODUCTO_ARROZ, null);

        assertEquals(List.of(segundo, primero), historial);
        assertTrue(primero.isAnulado());
    }
}
