package ares.negocio.servicio;

import ares.datos.memoria.AlertaRepositoryEnMemoria;
import ares.datos.memoria.LoteRepositoryEnMemoria;
import ares.datos.memoria.MovimientoRepositoryEnMemoria;
import ares.datos.memoria.UsuarioRepositoryEnMemoria;
import ares.negocio.dominio.Alerta;
import ares.negocio.dominio.EstadoAlerta;
import ares.negocio.dominio.Lote;
import ares.negocio.dominio.MovimientoInventario;
import ares.negocio.dominio.Producto;
import ares.negocio.dominio.ReglaNegocioException;
import ares.negocio.dominio.RolUsuario;
import ares.negocio.dominio.TipoAlerta;
import ares.negocio.dominio.TipoMovimiento;
import ares.negocio.dominio.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CU-01-HU-01: qué lotes lista el servicio y en qué orden.
 * CU-01-HU-02: priorizar lotes y registrar bajas por vencimiento.
 * No usa Spring ni base de datos: repositorios en memoria y una fecha fija.
 */
class VencimientoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 4);

    private LoteRepositoryEnMemoria loteRepository;
    private MovimientoRepositoryEnMemoria movimientoRepository;
    private AlertaRepositoryEnMemoria alertaRepository;
    private UsuarioRepositoryEnMemoria usuarioRepository;
    private VencimientoService servicio;
    private Long supervisorId;
    private Usuario supervisor;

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
        movimientoRepository = new MovimientoRepositoryEnMemoria();
        alertaRepository = new AlertaRepositoryEnMemoria();
        usuarioRepository = new UsuarioRepositoryEnMemoria();
        servicio = new VencimientoService(loteRepository, movimientoRepository, alertaRepository,
                usuarioRepository);
        supervisor = new Usuario("Nora", "nora", RolUsuario.SUPERVISOR, "hash");
        supervisorId = usuarioRepository.agregar(supervisor);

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
    void laClaseEsDeSoloLecturaPorDefecto() {
        Transactional transaccional = VencimientoService.class.getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        assertTrue(transaccional.readOnly());
    }

    @Test
    void losMetodosQueEscribenTienenSuPropioTransactionalSinSoloLectura() throws NoSuchMethodException {
        List<Method> escritura = List.of(
                VencimientoService.class.getMethod("priorizar", Long.class),
                VencimientoService.class.getMethod("priorizar", Long.class, LocalDate.class),
                VencimientoService.class.getMethod("registrarBaja", Long.class, int.class, String.class,
                        Long.class),
                VencimientoService.class.getMethod("registrarBaja", Long.class, int.class, String.class,
                        Long.class, LocalDate.class));

        for (Method metodo : escritura) {
            Transactional transaccional = metodo.getAnnotation(Transactional.class);
            assertNotNull(transaccional, metodo + " debe declarar @Transactional");
            assertFalse(transaccional.readOnly(), metodo + " no puede ser de solo lectura");
        }
    }

    // ---------- CU-01-HU-02: priorizar

    /** El repositorio en memoria busca por posición (1 = el primero que se guardó). */
    private Long idDe(Lote lote) {
        return (long) loteRepository.todos().indexOf(lote) + 1;
    }

    private Alerta alertaAbiertaDe(Lote lote, TipoAlerta tipo) {
        Alerta alerta = Alerta.deVencimiento(tipo, lote);
        alertaRepository.guardar(alerta);
        return alerta;
    }

    @Test
    void priorizar_marcaElLoteYConservaSuAlertaAbierta() {
        Alerta alerta = alertaAbiertaDe(lecheEnPlazo, TipoAlerta.PROXIMO_A_VENCER);

        servicio.priorizar(idDe(lecheEnPlazo), HOY);

        assertTrue(lecheEnPlazo.isPriorizado());
        assertTrue(alerta.estaAbierta());
        assertEquals(1, alertaRepository.todas().size());
        assertEquals(8, lecheEnPlazo.getCantidadDisponible());
    }

    @Test
    void priorizar_loteEnPlazoSinAlerta_creaYGuardaLaAlertaDeVencimiento() {
        servicio.priorizar(idDe(lecheEnPlazo), HOY);

        assertTrue(lecheEnPlazo.isPriorizado());
        assertEquals(1, alertaRepository.todas().size());
        Alerta creada = alertaRepository.todas().get(0);
        assertEquals(TipoAlerta.PROXIMO_A_VENCER, creada.getTipo());
        assertTrue(creada.estaAbierta());
        assertSame(lecheEnPlazo, creada.getLote());
    }

    @Test
    void priorizar_loteYaPriorizado_esIdempotente() {
        servicio.priorizar(idDe(yogurPriorizado), HOY);
        servicio.priorizar(idDe(yogurPriorizado), HOY);

        assertTrue(yogurPriorizado.isPriorizado());
        assertEquals(1, alertaRepository.todas().size());
    }

    @Test
    void priorizar_loteVencido_rechazaYNoCambiaNada() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.priorizar(idDe(panVencido), HOY));

        assertEquals("El lote ya venció: no se puede vender. Regístralo como baja.", error.getMessage());
        assertFalse(panVencido.isPriorizado());
        assertTrue(alertaRepository.todas().isEmpty());
    }

    @Test
    void priorizar_loteSinExistencias_rechaza() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.priorizar(idDe(yogurSinExistencias), HOY));

        assertEquals("El lote no tiene existencias para priorizar.", error.getMessage());
        assertFalse(yogurSinExistencias.isPriorizado());
    }

    @Test
    void priorizar_loteInexistente_rechaza() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.priorizar(999L, HOY));

        assertEquals("El lote seleccionado no existe.", error.getMessage());
    }

    @Test
    void priorizar_sinIdDeLote_rechaza() {
        assertThrows(ReglaNegocioException.class, () -> servicio.priorizar(null, HOY));
    }

    @Test
    void priorizar_sinParametroDeFecha_rechazaUnLoteInexistente() {
        assertThrows(ReglaNegocioException.class, () -> servicio.priorizar(999L));
    }

    // ---------- CU-01-HU-02: bajas

    @Test
    void registrarBaja_descuentaElStockYDejaUnMovimientoBajaVencimiento() {
        Alerta alerta = alertaAbiertaDe(lecheEnPlazo, TipoAlerta.PROXIMO_A_VENCER);

        servicio.registrarBaja(idDe(lecheEnPlazo), 3, "Empaque abierto", supervisorId, HOY);

        assertEquals(5, lecheEnPlazo.getCantidadDisponible());
        assertEquals(1, movimientoRepository.todos().size());
        MovimientoInventario movimiento = movimientoRepository.todos().get(0);
        assertEquals(TipoMovimiento.BAJA_VENCIMIENTO, movimiento.getTipo());
        assertEquals(3, movimiento.getCantidad());
        assertSame(lecheEnPlazo, movimiento.getLote());
        assertSame(supervisor, movimiento.getUsuario());
        assertEquals("Empaque abierto", movimiento.getMotivo());
        assertTrue(alerta.estaAbierta(), "Una baja parcial no atiende todo el lote: la alerta sigue abierta.");
    }

    @Test
    void registrarBaja_sinMotivo_guardaElMovimientoSinMotivo() {
        servicio.registrarBaja(idDe(lecheEnPlazo), 1, null, supervisorId, HOY);

        assertEquals(1, movimientoRepository.todos().size());
        assertNull(movimientoRepository.todos().get(0).getMotivo());
    }

    @Test
    void registrarBaja_mayorQueLaExistencia_rechazaSinCambios() {
        Alerta alerta = alertaAbiertaDe(lecheEnPlazo, TipoAlerta.PROXIMO_A_VENCER);

        assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarBaja(idDe(lecheEnPlazo), 9, "Demasiado", supervisorId, HOY));

        assertEquals(8, lecheEnPlazo.getCantidadDisponible());
        assertTrue(movimientoRepository.todos().isEmpty());
        assertTrue(alerta.estaAbierta());
        assertEquals(1, alertaRepository.todas().size());
    }

    @Test
    void registrarBaja_cantidadCeroONegativa_rechazaSinCambios() {
        assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarBaja(idDe(lecheEnPlazo), 0, null, supervisorId, HOY));
        assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarBaja(idDe(lecheEnPlazo), -2, null, supervisorId, HOY));

        assertEquals(8, lecheEnPlazo.getCantidadDisponible());
        assertTrue(movimientoRepository.todos().isEmpty());
    }

    @Test
    void registrarBaja_total_cierraLaAlertaYElLoteSaleDeProximosAVencer() {
        Alerta alerta = alertaAbiertaDe(lecheEnPlazo, TipoAlerta.PROXIMO_A_VENCER);

        servicio.registrarBaja(idDe(lecheEnPlazo), 8, null, supervisorId, HOY);

        assertEquals(0, lecheEnPlazo.getCantidadDisponible());
        assertEquals(EstadoAlerta.CERRADA, alerta.getEstado());
        assertFalse(servicio.listarProximosAVencer(HOY).contains(lecheEnPlazo));
        assertEquals(1, movimientoRepository.todos().size());
    }

    @Test
    void registrarBaja_parcialDeUnLoteVencidoSinAlerta_creaYGuardaLaAlertaVencido() {
        servicio.registrarBaja(idDe(panVencido), 1, "Moho", supervisorId, HOY);

        assertEquals(1, panVencido.getCantidadDisponible());
        assertEquals(1, alertaRepository.todas().size());
        Alerta creada = alertaRepository.todas().get(0);
        assertEquals(TipoAlerta.VENCIDO, creada.getTipo());
        assertTrue(creada.estaAbierta());
    }

    @Test
    void registrarBaja_loteInexistente_rechazaSinGuardarNada() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarBaja(999L, 1, null, supervisorId, HOY));

        assertEquals("El lote seleccionado no existe.", error.getMessage());
        assertTrue(movimientoRepository.todos().isEmpty());
    }

    @Test
    void registrarBaja_usuarioInexistente_rechazaSinCambios() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarBaja(idDe(lecheEnPlazo), 1, null, 999L, HOY));

        assertEquals("El usuario no existe.", error.getMessage());
        assertEquals(8, lecheEnPlazo.getCantidadDisponible());
        assertTrue(movimientoRepository.todos().isEmpty());
    }

    @Test
    void registrarBaja_sinParametroDeFecha_rechazaUnLoteInexistente() {
        assertThrows(ReglaNegocioException.class, () -> servicio.registrarBaja(999L, 1, null, supervisorId));
    }
}
