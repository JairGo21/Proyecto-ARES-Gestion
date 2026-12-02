package ares.negocio.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import ares.utilidades.FechaHoraBogota;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Registro de una entrada, una salida o una baja sobre un lote.
 * Es el historial: el consumo reciente (CU-02) y el historial de ventas (CU-05)
 * salen de aquí, por eso no hay tablas Venta ni DetalleVenta.
 */
@Entity
@Table(name = "movimiento_inventario")
public class MovimientoInventario {

    /** Igual al largo de la columna movimiento_inventario.motivo_anulacion. */
    private static final int LONGITUD_MAXIMA_MOTIVO = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoMovimiento tipo;

    @Column(name = "cantidad", nullable = false)
    private int cantidad;

    @Column(name = "fecha", nullable = false)
    private LocalDateTime fecha;

    @Column(name = "motivo", length = 255)
    private String motivo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lote_id", nullable = false)
    private Lote lote;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    /** CU-08: un movimiento anulado no se elimina; queda marcado y sigue en el historial. */
    @Column(name = "anulado", nullable = false)
    private boolean anulado;

    @Column(name = "motivo_anulacion", length = 255)
    private String motivoAnulacion;

    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_anulacion_id")
    private Usuario usuarioAnulacion;

    /** Constructor vacío que exige JPA. No usarlo en el código del negocio. */
    protected MovimientoInventario() {
    }

    public MovimientoInventario(TipoMovimiento tipo, int cantidad, Lote lote, Usuario usuario) {
        this(tipo, cantidad, lote, usuario, null);
    }

    public MovimientoInventario(TipoMovimiento tipo, int cantidad, Lote lote, Usuario usuario, String motivo) {
        if (tipo == null) {
            throw new ReglaNegocioException("El movimiento debe tener un tipo.");
        }
        if (cantidad <= 0) {
            throw new ReglaNegocioException("La cantidad del movimiento debe ser mayor que cero.");
        }
        if (lote == null) {
            throw new ReglaNegocioException("El movimiento debe afectar un lote.");
        }
        if (usuario == null) {
            throw new ReglaNegocioException("El movimiento debe tener un usuario que lo registra.");
        }
        this.tipo = tipo;
        this.cantidad = cantidad;
        this.lote = lote;
        this.usuario = usuario;
        this.motivo = (motivo == null || motivo.isBlank()) ? null : motivo.trim();
        this.fecha = FechaHoraBogota.ahora();
    }

    /**
     * Regla de CU-08-HU-01: anula el movimiento y revierte su efecto en el lote. El orden es fijo:
     * primero se valida y se revierte, y SOLO entonces se marca; si algo lanza, nada queda marcado.
     * No se crea ningún contra-movimiento: el original queda como historial.
     */
    public void anular(String motivo, Usuario responsable) {
        validarAnulable();
        if (motivo == null || motivo.isBlank()) {
            throw new ReglaNegocioException("Indica el motivo de la anulación.");
        }
        if (motivo.trim().length() > LONGITUD_MAXIMA_MOTIVO) {
            throw new ReglaNegocioException(
                    "El motivo de la anulación no puede superar los " + LONGITUD_MAXIMA_MOTIVO + " caracteres.");
        }
        if (responsable == null) {
            throw new ReglaNegocioException("La anulación debe tener un responsable.");
        }
        aplicarReversionEnLote();
        this.anulado = true;
        this.motivoAnulacion = motivo.trim();
        this.fechaAnulacion = FechaHoraBogota.ahora();
        this.usuarioAnulacion = responsable;
    }

    /** CU-08-HU-02, criterio 1: mensaje con fecha y responsable de la primera anulación. */
    private void validarAnulable() {
        if (anulado) {
            if (fechaAnulacion != null && usuarioAnulacion != null) {
                String fecha = fechaAnulacion.format(
                        DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm"));
                throw new ReglaNegocioException(
                        "Este movimiento ya fue anulado el " + fecha
                                + " por " + usuarioAnulacion.getNombre() + ".");
            }
            throw new ReglaNegocioException("Este movimiento ya fue anulado.");
        }
    }

    /**
     * CU-08-HU-02, criterio 2: valida que revertir una ENTRADA no deje el lote en negativo.
     * Solo aplica a ENTRADA: una salida o baja siempre repone, nunca resta.
     */
    private void validarQueLaReversionNoDejeInventarioNegativo() {
        if (tipo == TipoMovimiento.ENTRADA) {
            int disponible = lote.getCantidadDisponible();
            if (disponible < cantidad) {
                int faltante = cantidad - disponible;
                throw new ReglaNegocioException(
                        "No se puede anular esta entrada de " + lote.getProducto().getNombre()
                                + ": ingresó " + cantidad + " unidades al lote y hoy solo quedan "
                                + disponible + ", así que el lote quedaría en -" + faltante
                                + ". Primero anula o corrige las salidas y bajas que ya consumieron"
                                + " esas unidades.");
            }
        }
    }

    /**
     * Punto de extensión (CU-08-HU-02 agrega una validación previa al inicio).
     * Una entrada se revierte descontando del lote; una salida o una baja, reponiendo en él.
     */
    private void aplicarReversionEnLote() {
        validarQueLaReversionNoDejeInventarioNegativo();
        switch (tipo) {
            case ENTRADA -> lote.descontarExistencias(cantidad);
            case SALIDA_VENTA, BAJA_VENCIMIENTO, BAJA_DANO, BAJA_OTRO -> lote.reponerExistencias(cantidad);
            case ANULACION -> throw new ReglaNegocioException("Este tipo de movimiento no se puede anular.");
        }
    }

    public boolean isAnulado() {
        return anulado;
    }

    public boolean estaVigente() {
        return !anulado;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    public Usuario getUsuarioAnulacion() {
        return usuarioAnulacion;
    }

    /** Atajo para las vistas: el producto del lote afectado. */
    public Producto getProducto() {
        return lote.getProducto();
    }

    public Long getId() {
        return id;
    }

    public TipoMovimiento getTipo() {
        return tipo;
    }

    public int getCantidad() {
        return cantidad;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public String getMotivo() {
        return motivo;
    }

    public Lote getLote() {
        return lote;
    }

    public Usuario getUsuario() {
        return usuario;
    }
}
