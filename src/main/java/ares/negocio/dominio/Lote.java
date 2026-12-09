package ares.negocio.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import ares.utilidades.FechaHoraBogota;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Existencias de un producto que entraron juntas y comparten fecha de vencimiento.
 */
@Entity
@Table(name = "lote")
public class Lote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    /** [0..1]: los productos no perecederos (y algunos perecederos) no tienen fecha. */
    @Column(name = "fecha_vencimiento")
    private LocalDate fechaVencimiento;

    @Column(name = "cantidad_disponible", nullable = false)
    private int cantidadDisponible;

    @Column(name = "priorizado", nullable = false)
    private boolean priorizado;

    /** Alerta 0..* --señala-- 0..1 Lote (solo las alertas de vencimiento). */
    @OneToMany(mappedBy = "lote")
    private List<Alerta> alertas = new ArrayList<>();

    /** Constructor vacío que exige JPA. No usarlo en el código del negocio. */
    protected Lote() {
    }

    public Lote(Producto producto, int cantidad, LocalDate fechaVencimiento) {
        if (producto == null) {
            throw new ReglaNegocioException("El lote debe pertenecer a un producto.");
        }
        if (cantidad <= 0) {
            throw new ReglaNegocioException("La cantidad del lote debe ser mayor que cero.");
        }
        this.producto = producto;
        this.cantidadDisponible = cantidad;
        this.fechaVencimiento = fechaVencimiento;
        this.priorizado = false;
        producto.agregarLote(this);
    }

    /**
     * Regla central de CU-01 (baja por vencimiento) y CU-04 (venta o baja):
     * rechaza 0, negativos y cantidades mayores que la disponible; descuenta;
     * y si el lote queda en 0, cierra sus alertas abiertas.
     */
    public void descontarExistencias(int cantidad) {
        if (cantidad <= 0) {
            throw new ReglaNegocioException("La cantidad a descontar debe ser mayor que cero.");
        }
        if (cantidad > cantidadDisponible) {
            throw new ReglaNegocioException("La cantidad (" + cantidad
                    + ") supera la existencia del lote (" + cantidadDisponible + ").");
        }
        cantidadDisponible -= cantidad;
        if (cantidadDisponible == 0) {
            alertas.stream().filter(Alerta::estaAbierta).forEach(Alerta::cerrar);
        }
    }

    /**
     * Regla de CU-08-HU-01: devuelve existencias al lote (revierte una salida o una baja anulada).
     * Solo suma; no toca las alertas.
     */
    public void reponerExistencias(int cantidad) {
        if (cantidad <= 0) {
            throw new ReglaNegocioException("La cantidad a reponer debe ser mayor que cero.");
        }
        cantidadDisponible += cantidad;
    }

    public void priorizar() {
        this.priorizado = true;
    }

    /**
     * Regla de CU-01-HU-02: solo se prioriza para vender un lote que todavía se puede vender, es
     * decir, con existencias y sin vencer. Un lote vencido no se prioriza: se da de baja.
     * Es idempotente: priorizar un lote ya priorizado no cambia nada.
     */
    public void priorizarParaVenta() {
        priorizarParaVenta(FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar la regla sin depender del reloj. */
    public void priorizarParaVenta(LocalDate hoy) {
        if (cantidadDisponible <= 0) {
            throw new ReglaNegocioException("El lote no tiene existencias para priorizar.");
        }
        if (estaVencido(hoy)) {
            throw new ReglaNegocioException("El lote ya venció: no se puede vender. Regístralo como baja.");
        }
        priorizar();
    }

    /**
     * Regla de CU-01-HU-02: deja las alertas de vencimiento del lote acordes con su situación.
     * Un lote que no se atiende conserva su alerta abierta; una alerta solo se cierra cuando el lote
     * sale del plazo de aviso (o se queda sin existencias) o cuando cambia de tipo.
     * Devuelve la alerta NUEVA si se creó (quien llama debe guardarla) o vacío si no hubo que crear una.
     */
    public Optional<Alerta> evaluarAlertaVencimiento() {
        return evaluarAlertaVencimiento(FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar la regla sin depender del reloj. */
    public Optional<Alerta> evaluarAlertaVencimiento(LocalDate hoy) {
        List<Alerta> abiertas = alertas.stream()
                .filter(Alerta::estaAbierta)
                .filter(alerta -> alerta.getTipo() != TipoAlerta.STOCK_MINIMO)
                .toList();
        if (!estaEnPlazoDeAviso(hoy)) {
            abiertas.forEach(Alerta::cerrar);
            return Optional.empty();
        }
        TipoAlerta tipo = estaVencido(hoy) ? TipoAlerta.VENCIDO : TipoAlerta.PROXIMO_A_VENCER;
        if (abiertas.stream().anyMatch(alerta -> alerta.getTipo() == tipo)) {
            abiertas.stream().filter(alerta -> alerta.getTipo() != tipo).forEach(Alerta::cerrar);
            return Optional.empty();
        }
        abiertas.forEach(Alerta::cerrar);
        return Optional.of(Alerta.deVencimiento(tipo, this));
    }

    public boolean estaVencido() {
        return estaVencido(FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar la regla sin depender del reloj. */
    public boolean estaVencido(LocalDate hoy) {
        return fechaVencimiento != null && fechaVencimiento.isBefore(hoy);
    }

    /**
     * Regla de CU-01: el lote debe atenderse si tiene existencias, tiene fecha de vencimiento y le
     * quedan, como máximo, los días de aviso de su producto. Incluye los lotes que YA vencieron
     * (días restantes negativos) mientras conserven existencias. Un lote sin fecha nunca entra.
     */
    public boolean estaEnPlazoDeAviso() {
        return estaEnPlazoDeAviso(FechaHoraBogota.hoy());
    }

    /** Versión con fecha explícita para poder probar la regla sin depender del reloj. */
    public boolean estaEnPlazoDeAviso(LocalDate hoy) {
        if (cantidadDisponible <= 0 || fechaVencimiento == null) {
            return false;
        }
        return getDiasRestantes(hoy) <= producto.getDiasAviso();
    }

    /** Atributo derivado /diasRestantes. Es null si el lote no tiene fecha de vencimiento. */
    public Integer getDiasRestantes() {
        return getDiasRestantes(FechaHoraBogota.hoy());
    }

    public Integer getDiasRestantes(LocalDate hoy) {
        if (fechaVencimiento == null) {
            return null;
        }
        return (int) ChronoUnit.DAYS.between(hoy, fechaVencimiento);
    }

    /** Lo llama Alerta.deVencimiento para que el lote conozca su alerta. */
    void agregarAlerta(Alerta alerta) {
        alertas.add(alerta);
    }

    public Long getId() {
        return id;
    }

    public Producto getProducto() {
        return producto;
    }

    public LocalDate getFechaVencimiento() {
        return fechaVencimiento;
    }

    public int getCantidadDisponible() {
        return cantidadDisponible;
    }

    public boolean isPriorizado() {
        return priorizado;
    }

    public List<Alerta> getAlertas() {
        return Collections.unmodifiableList(alertas);
    }
}
