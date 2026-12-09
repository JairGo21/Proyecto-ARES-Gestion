package ares.presentacion;

import ares.datos.MovimientoRepository;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Frontera de CU-08-HU-01: permisos, mensajes y qué deja el controlador en el modelo.
 * Las reglas se prueban en MovimientoInventarioTest y AnulacionServiceTest.
 * Los datos de V2 se usan solo como base (usuarios 1, 2 y 3 y el lote 1): cada prueba crea su propio
 * movimiento y no afirma ids en posiciones fijas ni fechas absolutas, porque las fechas de V2 son
 * relativas a CURRENT_DATE de la base de datos y no a la zona de Bogotá.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MovimientoControllerTest {

    private static final Long FREDDY_ADMINISTRADOR = 1L;
    private static final Long SUPERVISOR = 2L;
    private static final Long AUXILIAR = 3L;
    private static final Long LOTE_LECHE = 1L;
    private static final int CANTIDAD_SALIDA = 2;

    @Autowired private MovimientoController controller;
    @Autowired private SesionUsuario sesionUsuario;
    @Autowired private MovimientoRepository movimientoRepository;
    @PersistenceContext private EntityManager em;

    private Long productoId;
    private int stockDelLoteAntes;      // existencias del lote ANTES de la salida de la prueba
    private MovimientoInventario salida;

    @BeforeEach
    void crearUnaSalida() {
        Lote lote = em.find(Lote.class, LOTE_LECHE);
        Usuario auxiliar = em.find(Usuario.class, AUXILIAR);
        productoId = lote.getProducto().getId();
        stockDelLoteAntes = lote.getCantidadDisponible();
        lote.descontarExistencias(CANTIDAD_SALIDA);
        salida = movimientoRepository.guardar(
                new MovimientoInventario(TipoMovimiento.SALIDA_VENTA, CANTIDAD_SALIDA, lote, auxiliar));
        em.flush();
    }

    private MockHttpSession sesionDe(Long usuarioId) {
        MockHttpSession sesion = new MockHttpSession();
        sesionUsuario.cambiarUsuario(sesion, usuarioId);
        return sesion;
    }

    private long totalMovimientos() {
        return em.createQuery("select count(m) from MovimientoInventario m", Long.class).getSingleResult();
    }

    private Lote loteDesdeLaBase() {
        em.flush();
        em.clear();
        return em.find(Lote.class, LOTE_LECHE);
    }

    // ---------- GET /movimientos

    @Test
    void verHistorial_comoAdministrador_puedeAnular() {
        ExtendedModelMap model = new ExtendedModelMap();

        String vista = controller.verHistorial(productoId, null, sesionDe(FREDDY_ADMINISTRADOR), model);

        assertEquals("movimientos/historial", vista);
        assertEquals(true, model.getAttribute("puedeAnular"));
        assertNull(model.getAttribute("fecha"));
        assertTrue(movimientosDe(model).contains(salida));
    }

    @Test
    void verHistorial_comoSupervisorOAuxiliar_noPuedeAnular() {
        ExtendedModelMap comoSupervisor = new ExtendedModelMap();
        ExtendedModelMap comoAuxiliar = new ExtendedModelMap();

        controller.verHistorial(productoId, null, sesionDe(SUPERVISOR), comoSupervisor);
        controller.verHistorial(productoId, null, sesionDe(AUXILIAR), comoAuxiliar);

        assertEquals(false, comoSupervisor.getAttribute("puedeAnular"));
        assertEquals(false, comoAuxiliar.getAttribute("puedeAnular"));
    }

    @Test
    void verHistorial_conFecha_traeSoloLosMovimientosDeEseDia() {
        LocalDate diaDeLaSalida = salida.getFecha().toLocalDate();
        ExtendedModelMap model = new ExtendedModelMap();

        controller.verHistorial(productoId, diaDeLaSalida, sesionDe(FREDDY_ADMINISTRADOR), model);

        assertEquals(diaDeLaSalida, model.getAttribute("fecha"));
        assertNotNull(model.getAttribute("producto"));
        assertTrue(movimientosDe(model).contains(salida));
        assertTrue(movimientosDe(model).stream()
                .allMatch(m -> m.getFecha().toLocalDate().equals(diaDeLaSalida)));
    }

    @Test
    void verHistorial_conFechaSinMovimientos_devuelveListaVacia() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller.verHistorial(productoId, LocalDate.of(2000, 1, 1), sesionDe(FREDDY_ADMINISTRADOR), model);

        assertTrue(movimientosDe(model).isEmpty());
    }

    @SuppressWarnings("unchecked")
    private List<MovimientoInventario> movimientosDe(ExtendedModelMap model) {
        return (List<MovimientoInventario>) model.getAttribute("movimientos");
    }

    // ---------- GET /movimientos/{id}/anular

    @Test
    void formularioAnular_comoAdministrador_muestraLosDatosDelMovimiento() {
        ExtendedModelMap model = new ExtendedModelMap();

        String vista = controller.formularioAnular(salida.getId(), sesionDe(FREDDY_ADMINISTRADOR), model);

        assertEquals("movimientos/anular", vista);
        assertEquals(true, model.getAttribute("puedeAnular"));
        MovimientoInventario mostrado = (MovimientoInventario) model.getAttribute("movimiento");
        assertEquals(salida.getId(), mostrado.getId());
    }

    @Test
    void formularioAnular_comoSupervisorOAuxiliar_muestraElAvisoYNoElMovimiento() {
        for (Long rol : List.of(SUPERVISOR, AUXILIAR)) {
            ExtendedModelMap model = new ExtendedModelMap();

            String vista = controller.formularioAnular(salida.getId(), sesionDe(rol), model);

            assertEquals("movimientos/anular", vista);
            assertEquals(false, model.getAttribute("puedeAnular"));
            assertNull(model.getAttribute("movimiento"));
        }
    }

    @Test
    void formularioAnular_movimientoInexistente_muestraElError() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller.formularioAnular(999_999L, sesionDe(FREDDY_ADMINISTRADOR), model);

        assertEquals("El movimiento seleccionado no existe.", model.getAttribute("error"));
    }

    // ---------- POST /movimientos/{id}/anular

    @Test
    void anular_comoAdministrador_revierteElStockMarcaElOriginalYRedirige() {
        long totalAntes = totalMovimientos();
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.anular(salida.getId(), "Se digitó por error",
                sesionDe(FREDDY_ADMINISTRADOR), model, flash);

        assertEquals("redirect:/movimientos?productoId=" + productoId, vista);
        assertEquals("Movimiento anulado.", flash.getFlashAttributes().get("mensajeExito"));
        assertNull(model.getAttribute("error"));

        Lote lote = loteDesdeLaBase();
        assertEquals(stockDelLoteAntes, lote.getCantidadDisponible());
        MovimientoInventario leido = em.find(MovimientoInventario.class, salida.getId());
        assertTrue(leido.isAnulado());
        assertEquals("Se digitó por error", leido.getMotivoAnulacion());
        assertNotNull(leido.getFechaAnulacion());
        assertEquals(FREDDY_ADMINISTRADOR, leido.getUsuarioAnulacion().getId());
        assertEquals(totalAntes, totalMovimientos(), "El original no se borra y no se crean contra-movimientos.");
    }

    @Test
    void anular_comoAuxiliar_muestraElAvisoYNoCambiaNada() {
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.anular(salida.getId(), "Intento", sesionDe(AUXILIAR), model, flash);

        assertEquals("movimientos/anular", vista);
        assertEquals(false, model.getAttribute("puedeAnular"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
        assertEquals(stockDelLoteAntes - CANTIDAD_SALIDA, loteDesdeLaBase().getCantidadDisponible());
        assertFalse(em.find(MovimientoInventario.class, salida.getId()).isAnulado());
    }

    @Test
    void anular_comoSupervisor_tampocoPuede() {
        ExtendedModelMap model = new ExtendedModelMap();

        String vista = controller.anular(salida.getId(), "Intento", sesionDe(SUPERVISOR), model,
                new RedirectAttributesModelMap());

        assertEquals("movimientos/anular", vista);
        assertEquals(false, model.getAttribute("puedeAnular"));
        assertFalse(em.find(MovimientoInventario.class, salida.getId()).isAnulado());
    }

    @Test
    void anular_sinMotivo_vuelveAMostrarElFormularioConElErrorYNoCambiaNada() {
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.anular(salida.getId(), "   ", sesionDe(FREDDY_ADMINISTRADOR), model, flash);

        assertEquals("movimientos/anular", vista);
        assertEquals("Indica el motivo de la anulación.", model.getAttribute("error"));
        assertEquals("   ", model.getAttribute("motivo"));
        assertNotNull(model.getAttribute("movimiento"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
        assertEquals(stockDelLoteAntes - CANTIDAD_SALIDA, loteDesdeLaBase().getCantidadDisponible());
        assertFalse(em.find(MovimientoInventario.class, salida.getId()).isAnulado());
    }

    @Test
    void anular_dosVeces_laSegundaSeRechazaYNoRepone() {
        controller.anular(salida.getId(), "Primera", sesionDe(FREDDY_ADMINISTRADOR), new ExtendedModelMap(),
                new RedirectAttributesModelMap());
        ExtendedModelMap model = new ExtendedModelMap();

        String vista = controller.anular(salida.getId(), "Segunda", sesionDe(FREDDY_ADMINISTRADOR), model,
                new RedirectAttributesModelMap());

        assertEquals("movimientos/anular", vista);
        assertNotNull(model.getAttribute("error"));
        assertEquals(stockDelLoteAntes, loteDesdeLaBase().getCantidadDisponible());
    }

    @Test
    void anular_movimientoInexistente_muestraElError() {
        ExtendedModelMap model = new ExtendedModelMap();

        String vista = controller.anular(999_999L, "Error", sesionDe(FREDDY_ADMINISTRADOR), model,
                new RedirectAttributesModelMap());

        assertEquals("movimientos/anular", vista);
        assertEquals("El movimiento seleccionado no existe.", model.getAttribute("error"));
    }

    // ---------- CU-08-HU-02

    @Test
    void anular_dosVeces_laSegundaDejaEnErrorMensajeConNombreDelResponsable() {
        // Primera anulación exitosa
        controller.anular(salida.getId(), "Primera", sesionDe(FREDDY_ADMINISTRADOR),
                new ExtendedModelMap(), new RedirectAttributesModelMap());

        // Segunda anulación: debe fallar con mensaje que contiene el nombre del responsable
        ExtendedModelMap model = new ExtendedModelMap();
        String vista = controller.anular(salida.getId(), "Segunda",
                sesionDe(FREDDY_ADMINISTRADOR), model, new RedirectAttributesModelMap());

        assertEquals("movimientos/anular", vista);
        String error = (String) model.getAttribute("error");
        assertNotNull(error, "Debe haber un mensaje de error");
        assertTrue(error.contains("Freddy Herrera"),
                "El mensaje debe contener el nombre del responsable de la primera anulación");
    }

    @Test
    void anular_entradaConsumida_dejaEnErrorMensajeExplicativoYNoCambiaElStock() {
        // Partimos del lote de leche tal como lo dejó @BeforeEach (con la salida de 2 unidades).
        // Registramos una entrada de 5 unidades sobre ese mismo lote.
        Lote lote = em.find(Lote.class, LOTE_LECHE);
        Usuario auxiliar = em.find(Usuario.class, AUXILIAR);

        MovimientoInventario entrada = movimientoRepository.guardar(
                new MovimientoInventario(TipoMovimiento.ENTRADA, 5, lote, auxiliar));
        // Consumir 3 de esas 5 unidades (simula ventas posteriores a la entrada).
        lote.descontarExistencias(3);
        em.flush();
        em.clear();

        // Leemos el stock AHORA (tras la entrada y el consumo) como referencia para el assert.
        // El lote tiene: (stock original - 2 de @BeforeEach + 5 de entrada - 3 consumidas).
        int stockJustesAntesDelPost = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();

        // Intentar anular la entrada: el lote tiene 2 menos de lo que entró (5 entrada, 3 quedan),
        // así que la reversión necesitaría descontar 5 pero solo hay stockJustesAntesDelPost < 5
        // → debe rechazarse con mensaje explicativo.
        ExtendedModelMap model = new ExtendedModelMap();
        String vista = controller.anular(entrada.getId(), "Error",
                sesionDe(FREDDY_ADMINISTRADOR), model, new RedirectAttributesModelMap());

        assertEquals("movimientos/anular", vista);
        String error = (String) model.getAttribute("error");
        assertNotNull(error, "Debe haber un mensaje de error");
        assertTrue(error.contains("5"), "El mensaje debe mencionar la cantidad de la entrada (5)");

        // El stock del lote NO debe haber cambiado tras el rechazo.
        em.flush();
        em.clear();
        int stockDespues = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();
        assertEquals(stockJustesAntesDelPost, stockDespues,
                "El stock no debe cambiar tras el rechazo");
    }
}
