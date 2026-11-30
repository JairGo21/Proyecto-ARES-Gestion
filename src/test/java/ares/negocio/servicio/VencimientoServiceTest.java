package ares.negocio.servicio;

import ares.datos.memoria.LoteRepositoryEnMemoria;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.Producto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CU-01-HU-01: qué lotes lista el servicio y en qué orden. No usa Spring ni base de datos. */
class VencimientoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);

    private LoteRepositoryEnMemoria loteRepository;
    private VencimientoService servicio;

    private Lote lecheEnPlazo;      // vence en 3 días, aviso de 5
    private Lote lecheLejana;       // vence en 12 días: fuera del plazo
    private Lote panVencido;        // venció hace 1 día, con existencias
    private Lote panQueVenceManana;         // vence mañana, aviso de 2
    private Lote huevosLejanos;     // vence en 20 días, aviso de 7: fuera del plazo
    private Lote quesoSinFecha;     // perecedero sin fecha: nunca entra
    private Lote yogurPriorizado;   // vence en 2 días, aviso de 4, ya priorizado
    private Lote yogurSinExistencias;

    @BeforeEach
    void preparar() {
        loteRepository = new LoteRepositoryEnMemoria();
        servicio = new VencimientoService(loteRepository);

        Producto leche = new Producto("Leche entera 1 L", true, 12, 5);
        Producto pan = new Producto("Pan tajado 500 g", true, 5, 2);
        Producto huevos = new Producto("Huevos AA x 30", true, 3, 7);
        Producto queso = new Producto("Queso campesino 500 g", true, 2, 3);
        Producto yogur = new Producto("Yogur de fresa 200 g", true, 6, 4);

        lecheEnPlazo = new Lote(leche, 8, HOY.plusDays(3));
        lecheLejana = new Lote(leche, 20, HOY.plusDays(12));
        panVencido = new Lote(pan, 2, HOY.minusDays(1));
        panQueVenceManana = new Lote(pan, 6, HOY.plusDays(1));
        huevosLejanos = new Lote(huevos, 10, HOY.plusDays(20));
        quesoSinFecha = new Lote(queso, 4, null);
        yogurPriorizado = new Lote(yogur, 4, HOY.plusDays(2));
        yogurPriorizado.priorizar();
        yogurSinExistencias = new Lote(yogur, 3, HOY.plusDays(1));
        yogurSinExistencias.descontarExistencias(3);

        // Se guardan desordenados a propósito: el orden lo pone la consulta y el servicio.
        for (Lote lote : List.of(lecheEnPlazo, lecheLejana, huevosLejanos, panQueVenceManana,
                quesoSinFecha, panVencido, yogurPriorizado, yogurSinExistencias)) {
            loteRepository.guardar(lote);
        }
    }

    @Test
    void listarProximosAVencer_devuelveSoloLosLotesDentroDelPlazoDeAviso() {
        List<Lote> lotes = servicio.listarProximosAVencer(HOY);

        assertEquals(4, lotes.size());
        assertFalse(lotes.contains(lecheLejana));
        assertFalse(lotes.contains(huevosLejanos));
    }

    @Test
    void listarProximosAVencer_incluyeLosYaVencidosConExistencias() {
        assertTrue(servicio.listarProximosAVencer(HOY).contains(panVencido));
    }

    @Test
    void listarProximosAVencer_excluyeLosLotesSinFechaOSinExistencias() {
        List<Lote> lotes = servicio.listarProximosAVencer(HOY);

        assertFalse(lotes.contains(quesoSinFecha));
        assertFalse(lotes.contains(yogurSinExistencias));
    }

    @Test
    void listarProximosAVencer_ordenaDelVencimientoMasCercanoAlMasLejano() {
        List<Lote> lotes = servicio.listarProximosAVencer(HOY);

        assertEquals(List.of(panVencido, panQueVenceManana, yogurPriorizado, lecheEnPlazo), lotes);
    }

    @Test
    void listarProximosAVencer_noCambiaExistenciasNiPrioridadNiLotes() {
        servicio.listarProximosAVencer(HOY);

        assertEquals(8, lecheEnPlazo.getCantidadDisponible());
        assertEquals(2, panVencido.getCantidadDisponible());
        assertEquals(4, yogurPriorizado.getCantidadDisponible());
        assertTrue(yogurPriorizado.isPriorizado());
        assertFalse(lecheEnPlazo.isPriorizado());
        assertEquals(8, loteRepository.todos().size());
    }

    @Test
    void listarProximosAVencer_sinParametro_usaLaFechaDeHoy() {
        assertNotNull(servicio.listarProximosAVencer());
    }

    @Test
    void elServicioEsSoloDeLectura() {
        Transactional transaccional = VencimientoService.class.getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        assertTrue(transaccional.readOnly());
    }
}
