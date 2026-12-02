package ares.datos;

import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Migración V7 (CU-08-HU-01) contra la H2 de pruebas: el mapeo JPA coincide con las columnas nuevas
 * y el CHECK ck_movimiento_anulacion mantiene coherentes los tres campos de anulación.
 * Con los datos de V2 no se afirman ids en posiciones fijas ni fechas absolutas.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PersistenciaAnulacionTest {

    private static final Long ADMINISTRADOR = 1L;

    @Autowired private ProductoRepository productoRepository;
    @Autowired private LoteRepository loteRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @PersistenceContext private EntityManager em;

    private Long idDeUnMovimientoDeV2() {
        return em.createQuery("select min(m.id) from MovimientoInventario m", Long.class).getSingleResult();
    }

    @Test
    void losMovimientosDeV2_quedanVigentesYSinDatosDeAnulacion() {
        Long total = em.createQuery("select count(m) from MovimientoInventario m", Long.class).getSingleResult();
        Long vigentes = em.createQuery(
                "select count(m) from MovimientoInventario m where m.anulado = false "
                        + "and m.motivoAnulacion is null and m.fechaAnulacion is null "
                        + "and m.usuarioAnulacion is null", Long.class).getSingleResult();

        assertTrue(total > 0);
        assertEquals(total, vigentes);
    }

    @Test
    void anular_seGuardaYSeLeeDeVueltaDesdeLaBaseSinBorrarElOriginal() {
        Usuario administrador = usuarioRepository.buscarPorId(ADMINISTRADOR).orElseThrow();
        Usuario auxiliar = usuarioRepository.buscarPorId(3L).orElseThrow();
        Producto producto = productoRepository.guardar(new Producto("Avena 400 g", false, 4, 0));
        Lote lote = loteRepository.guardar(new Lote(producto, 15, null));
        movimientoRepository.guardar(new MovimientoInventario(TipoMovimiento.ENTRADA, 15, lote, auxiliar));
        MovimientoInventario salida = new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 5, lote, auxiliar);
        lote.descontarExistencias(5);
        movimientoRepository.guardar(salida);
        em.flush();
        em.clear();

        MovimientoInventario aAnular = movimientoRepository.buscarPorId(salida.getId()).orElseThrow();
        aAnular.anular("Se digitó por error", administrador);
        loteRepository.guardar(aAnular.getLote());
        movimientoRepository.guardar(aAnular);
        em.flush();   // aquí falla si el mapeo o el CHECK no coinciden con la migración V7
        em.clear();

        MovimientoInventario leido = movimientoRepository.buscarPorId(salida.getId()).orElseThrow();
        assertTrue(leido.isAnulado());
        assertEquals("Se digitó por error", leido.getMotivoAnulacion());
        assertNotNull(leido.getFechaAnulacion());
        assertEquals(ADMINISTRADOR, leido.getUsuarioAnulacion().getId());
        assertEquals(15, loteRepository.buscarPorId(lote.getId()).orElseThrow().getCantidadDisponible());
        assertEquals(2, movimientoRepository.listarPorProducto(producto.getId()).size(),
                "El historial conserva el original anulado.");
    }

    @Test
    void buscarPorId_traeLoteProductoYUsuarioYDevuelveVacioSiNoExiste() {
        em.flush();
        em.clear();

        MovimientoInventario movimiento = movimientoRepository.buscarPorId(idDeUnMovimientoDeV2()).orElseThrow();

        var util = em.getEntityManagerFactory().getPersistenceUnitUtil();
        assertTrue(util.isLoaded(movimiento.getLote()));
        assertTrue(util.isLoaded(movimiento.getLote().getProducto()));
        assertTrue(util.isLoaded(movimiento.getUsuario()));
        assertFalse(movimientoRepository.buscarPorId(999_999L).isPresent());
        assertFalse(movimientoRepository.buscarPorId(null).isPresent());
    }

    @Test
    void check_anuladoSinMotivoFechaNiResponsable_seRechaza() {
        Long id = idDeUnMovimientoDeV2();

        assertThrows(RuntimeException.class, () -> em.createNativeQuery(
                        "update movimiento_inventario set anulado = true where id = :id")
                .setParameter("id", id).executeUpdate());
    }

    @Test
    void check_vigenteConDatosDeAnulacion_seRechaza() {
        Long id = idDeUnMovimientoDeV2();

        assertThrows(RuntimeException.class, () -> em.createNativeQuery(
                        "update movimiento_inventario set motivo_anulacion = 'Suelto' where id = :id")
                .setParameter("id", id).executeUpdate());
    }

    @Test
    void check_anuladoConLosTresCampos_seAcepta() {
        Long id = idDeUnMovimientoDeV2();

        int filas = em.createNativeQuery(
                        "update movimiento_inventario set anulado = true, motivo_anulacion = 'Error', "
                                + "fecha_anulacion = CURRENT_TIMESTAMP, usuario_anulacion_id = :usuario "
                                + "where id = :id")
                .setParameter("usuario", ADMINISTRADOR)
                .setParameter("id", id)
                .executeUpdate();

        assertEquals(1, filas);
    }

    // ---------- CU-08-HU-02: criterio 4 — listarVentasPorProductoEnRango excluye anuladas

    @Test
    void listarVentasPorProductoEnRango_excluyeLasVentasAnuladas() {
        Usuario administrador = usuarioRepository.buscarPorId(ADMINISTRADOR).orElseThrow();
        Usuario auxiliar = usuarioRepository.buscarPorId(3L).orElseThrow();
        Producto producto = productoRepository.guardar(new Producto("Panela 500 g", false, 5, 0));
        Lote lote = loteRepository.guardar(new Lote(producto, 30, null));

        // Venta vigente
        lote.descontarExistencias(10);
        MovimientoInventario vigente = movimientoRepository.guardar(
                new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 10, lote, auxiliar));

        // Venta que se va a anular
        lote.descontarExistencias(7);
        MovimientoInventario aAnular = movimientoRepository.guardar(
                new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, 7, lote, auxiliar));
        em.flush();
        em.clear();

        // Anular la segunda venta
        MovimientoInventario cargada = movimientoRepository.buscarPorId(aAnular.getId()).orElseThrow();
        cargada.anular("Error de registro", administrador);
        loteRepository.guardar(cargada.getLote());
        movimientoRepository.guardar(cargada);
        em.flush();
        em.clear();

        // listarVentasPorProductoEnRango NO debe devolver la anulada
        var desde = java.time.LocalDateTime.now().minusHours(1);
        var hasta = java.time.LocalDateTime.now().plusHours(1);
        var ventas = movimientoRepository.listarVentasPorProductoEnRango(producto.getId(), desde, hasta);

        assertEquals(1, ventas.size(), "Solo la venta vigente debe aparecer");
        assertEquals(vigente.getId(), ventas.get(0).getId());

        // listarPorProducto SÍ debe devolver ambas (incluida la anulada)
        var historial = movimientoRepository.listarPorProducto(producto.getId());
        assertEquals(2, historial.size(), "El historial completo incluye la anulada");
    }
}

