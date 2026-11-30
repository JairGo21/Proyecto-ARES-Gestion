package ares.presentacion;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Frontera de CU-01-HU-01: qué devuelve el controlador y qué deja en el modelo.
 * La regla del plazo de aviso se prueba en LoteTest y VencimientoServiceTest.
 * Datos de V2: pan vencido (lote 3), pan que vence mañana (4), yogur priorizado (5) y leche (1).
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
}
