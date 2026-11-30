package ares.presentacion;

import ares.negocio.dominio.Alerta;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.TipoAlerta;
import ares.negocio.dominio.TipoMovimiento;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Frontera de CU-01-HU-01: qué devuelve el controlador y qué deja en el modelo.
 * Frontera de CU-01-HU-02: permisos y mensajes de priorizar y dar de baja.
 * Las reglas (plazo de aviso, priorizar, descontar y alertas) se prueban en LoteTest y
 * VencimientoServiceTest.
 * Datos de V2: pan vencido (lote 3), pan que vence mañana (4), yogur priorizado (5) y leche (1).
 * Las fechas de V2 son relativas a CURRENT_DATE de la base de datos, no a la zona de Bogotá: las
 * pruebas de HU-02 usan el lote 1 (leche, vence en unos 3 días, con su alerta abierta), que no
 * depende de esa diferencia, y no afirman estados «vencido» absolutos.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class VencimientoControllerTest {

    private static final Long FREDDY_ADMINISTRADOR = 1L;
    private static final Long SUPERVISOR = 2L;
    private static final Long AUXILIAR = 3L;

    @Autowired private VencimientoController controller;
    @Autowired private SesionUsuario sesionUsuario;
    @PersistenceContext private EntityManager em;

    private MockHttpSession sesionDe(Long usuarioId) {
        MockHttpSession sesion = new MockHttpSession();
        sesionUsuario.cambiarUsuario(sesion, usuarioId);
        return sesion;
    }

    @SuppressWarnings("unchecked")
    private List<FilaVencimiento> filasDe(ExtendedModelMap model) {
        return (List<FilaVencimiento>) model.getAttribute("filas");
    }

    @Test
    void listar_comoSupervisor_muestraLosLotesEnPlazoOrdenadosPorVencimiento() {
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("vencimientos/lista", controller.listar(sesionDe(SUPERVISOR), model));

        assertEquals(true, model.getAttribute("puedeConsultar"));

        // Los lotes que SÍ deben aparecer según los datos de V2 (pan vencido, pan que vence pronto,
        // yogur priorizado y leche). No se afirma el id en una posición fija ni el estado "vencido"
        // absoluto: las fechas de V2 son relativas a CURRENT_DATE y dependerían de la hora en que
        // corre la prueba (el servidor de CI no está en la zona de Bogotá).
        List<Long> ids = filasDe(model).stream().map(FilaVencimiento::loteId).toList();
        assertTrue(ids.containsAll(List.of(1L, 3L, 4L, 5L)),
                "Deben aparecer los lotes 1, 3, 4 y 5; llegaron: " + ids);

        // Criterio de la historia: ordenados del vencimiento más cercano al más lejano.
        List<LocalDate> fechas = filasDe(model).stream()
                .map(FilaVencimiento::fechaVencimiento)
                .toList();
        assertEquals(fechas.stream().sorted(Comparator.naturalOrder()).toList(), fechas,
                "Las filas deben venir ordenadas por fecha de vencimiento ascendente.");

        // Como la lista va en orden ascendente, el primero es el de vencimiento más cercano:
        // ningún otro lote de la lista vence antes que él.
        FilaVencimiento primera = filasDe(model).get(0);
        assertTrue(fechas.stream().allMatch(f -> !f.isBefore(primera.fechaVencimiento())),
                "El primer lote debe ser el de vencimiento más cercano.");
    }

    @Test
    void listar_comoAdministrador_tambienPuedeConsultar() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller.listar(sesionDe(FREDDY_ADMINISTRADOR), model);

        assertEquals(true, model.getAttribute("puedeConsultar"));
        assertFalse(filasDe(model).isEmpty());
    }

    @Test
    void listar_comoAuxiliar_muestraElAvisoDePermisosYNoTraeLotes() {
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("vencimientos/lista", controller.listar(sesionDe(AUXILIAR), model));

        assertEquals(false, model.getAttribute("puedeConsultar"));
        assertTrue(filasDe(model).isEmpty());
    }

    @Test
    void listar_noIncluyeLotesSinFechaNiLotesLejanos() {
        ExtendedModelMap model = new ExtendedModelMap();

        controller.listar(sesionDe(SUPERVISOR), model);

        List<String> productos = filasDe(model).stream().map(FilaVencimiento::producto).toList();
        assertFalse(productos.contains("Queso campesino 500 g"));
        assertFalse(productos.contains("Huevos AA x 30"));
        assertFalse(productos.contains("Café molido 250 g"));
    }

    @Test
    void listar_noCambiaElStockNiElHistorial() {
        Long movimientosAntes = em.createQuery("select count(m) from MovimientoInventario m", Long.class)
                .getSingleResult();
        Long stockAntes = em.createQuery("select sum(l.cantidadDisponible) from Lote l", Long.class)
                .getSingleResult();

        controller.listar(sesionDe(SUPERVISOR), new ExtendedModelMap());
        em.flush();

        assertEquals(movimientosAntes, em.createQuery("select count(m) from MovimientoInventario m", Long.class)
                .getSingleResult());
        assertEquals(stockAntes, em.createQuery("select sum(l.cantidadDisponible) from Lote l", Long.class)
                .getSingleResult());
    }

    // ---------- CU-01-HU-02: priorizar y dar de baja

    private static final Long LOTE_LECHE = 1L;

    private Lote lecheDesdeLaBase() {
        em.flush();
        em.clear();
        return em.find(Lote.class, LOTE_LECHE);
    }

    private long bajasPorVencimiento() {
        return em.createQuery("select count(m) from MovimientoInventario m where m.tipo = :tipo", Long.class)
                .setParameter("tipo", TipoMovimiento.BAJA_VENCIMIENTO)
                .getSingleResult();
    }

    private boolean tieneAlertaDeVencimientoAbierta(Lote lote) {
        return lote.getAlertas().stream()
                .anyMatch(a -> a.estaAbierta() && a.getTipo() != TipoAlerta.STOCK_MINIMO);
    }

    @Test
    void priorizar_comoSupervisor_priorizaElLoteYConservaSuAlerta() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.priorizar(LOTE_LECHE, sesionDe(SUPERVISOR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertEquals("Lote priorizado.", flash.getFlashAttributes().get("mensajeExito"));
        assertNull(flash.getFlashAttributes().get("error"));
        Lote leche = lecheDesdeLaBase();
        assertTrue(leche.isPriorizado());
        assertTrue(tieneAlertaDeVencimientoAbierta(leche), "El lote no se atendió: su alerta sigue abierta.");
    }

    @Test
    void priorizar_comoAdministrador_tambienPuede() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        controller.priorizar(LOTE_LECHE, sesionDe(FREDDY_ADMINISTRADOR), flash);

        assertEquals("Lote priorizado.", flash.getFlashAttributes().get("mensajeExito"));
        assertTrue(lecheDesdeLaBase().isPriorizado());
    }

    @Test
    void priorizar_comoAuxiliar_avisaDePermisosYNoCambiaNada() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.priorizar(LOTE_LECHE, sesionDe(AUXILIAR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertTrue(String.valueOf(flash.getFlashAttributes().get("error")).contains("permisos"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
        assertFalse(lecheDesdeLaBase().isPriorizado());
    }

    @Test
    void priorizar_loteInexistente_muestraElMensajeDeLaRegla() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.priorizar(999_999L, sesionDe(SUPERVISOR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertEquals("El lote seleccionado no existe.", flash.getFlashAttributes().get("error"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
    }

    @Test
    void baja_comoSupervisor_descuentaElStockYRegistraElMovimiento() {
        int stockAntes = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();
        long bajasAntes = bajasPorVencimiento();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.baja(LOTE_LECHE, 3, "Empaque abierto", sesionDe(SUPERVISOR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertEquals("Baja registrada.", flash.getFlashAttributes().get("mensajeExito"));
        assertNull(flash.getFlashAttributes().get("error"));
        Lote leche = lecheDesdeLaBase();
        assertEquals(stockAntes - 3, leche.getCantidadDisponible());
        assertEquals(bajasAntes + 1, bajasPorVencimiento());
        Long delSupervisor = em.createQuery(
                        "select count(m) from MovimientoInventario m where m.tipo = :tipo "
                                + "and m.lote.id = :lote and m.usuario.id = :usuario and m.cantidad = 3 "
                                + "and m.motivo = 'Empaque abierto'", Long.class)
                .setParameter("tipo", TipoMovimiento.BAJA_VENCIMIENTO)
                .setParameter("lote", LOTE_LECHE)
                .setParameter("usuario", SUPERVISOR)
                .getSingleResult();
        assertEquals(1L, delSupervisor);
        assertTrue(tieneAlertaDeVencimientoAbierta(leche), "Una baja parcial no cierra la alerta del lote.");
    }

    @Test
    void baja_comoAuxiliar_avisaDePermisosYNoCambiaNada() {
        int stockAntes = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();
        long bajasAntes = bajasPorVencimiento();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.baja(LOTE_LECHE, 3, "Intento", sesionDe(AUXILIAR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertTrue(String.valueOf(flash.getFlashAttributes().get("error")).contains("permisos"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
        assertEquals(stockAntes, lecheDesdeLaBase().getCantidadDisponible());
        assertEquals(bajasAntes, bajasPorVencimiento());
    }

    @Test
    void baja_sinCantidad_pideLaCantidadYNoCambiaNada() {
        long bajasAntes = bajasPorVencimiento();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.baja(LOTE_LECHE, null, null, sesionDe(SUPERVISOR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertEquals("Indica la cantidad de la baja.", flash.getFlashAttributes().get("error"));
        assertEquals(bajasAntes, bajasPorVencimiento());
    }

    @Test
    void baja_mayorQueLaExistencia_muestraElErrorYNoCambiaNada() {
        int stockAntes = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();
        long bajasAntes = bajasPorVencimiento();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.baja(LOTE_LECHE, stockAntes + 1, null, sesionDe(SUPERVISOR), flash);

        assertEquals("redirect:/vencimientos", vista);
        assertTrue(String.valueOf(flash.getFlashAttributes().get("error")).contains("supera la existencia"));
        assertNull(flash.getFlashAttributes().get("mensajeExito"));
        assertEquals(stockAntes, em.find(Lote.class, LOTE_LECHE).getCantidadDisponible());
        assertEquals(bajasAntes, bajasPorVencimiento());
    }

    @Test
    void baja_totalDelLote_cierraSuAlertaYElLoteSaleDelListado() {
        int stock = em.find(Lote.class, LOTE_LECHE).getCantidadDisponible();
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        controller.baja(LOTE_LECHE, stock, null, sesionDe(SUPERVISOR), flash);

        assertEquals("Baja registrada.", flash.getFlashAttributes().get("mensajeExito"));
        Lote leche = lecheDesdeLaBase();
        assertEquals(0, leche.getCantidadDisponible());
        assertFalse(leche.getAlertas().stream().anyMatch(Alerta::estaAbierta));

        ExtendedModelMap model = new ExtendedModelMap();
        controller.listar(sesionDe(SUPERVISOR), model);
        assertFalse(filasDe(model).stream().anyMatch(f -> f.loteId().equals(LOTE_LECHE)));
    }
}
