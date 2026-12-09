# CU-08 — Anular un movimiento de inventario

---

## CU-08-HU-01 — Anular un movimiento de inventario

### Alcance

- Solo el **ADMINISTRADOR** anula movimientos; los demás roles ven un aviso de falta de permisos.
- Se busca el movimiento por producto y fecha (`/movimientos?productoId=…&fecha=aaaa-mm-dd`), se ven sus datos y se confirma con un motivo obligatorio.
- El original **no se elimina**: queda con `anulado = true`, motivo, fecha (hora de Bogotá) y responsable. Los anulados siguen apareciendo en el historial con la etiqueta ANULADO.
- No se crean filas `ANULACION` (el valor sigue en el enum, sin uso).

### Rutas

- GET `/movimientos?productoId&fecha` — historial con filtro opcional por fecha, columna Estado y botón «Anular» (solo administrador, solo filas vigentes).
- GET `/movimientos/{id}/anular` — datos del movimiento y formulario del motivo.
- POST `/movimientos/{id}/anular` — anula. Éxito: redirige a `/movimientos?productoId=<producto>` con «Movimiento anulado.». Regla violada: vuelve a `anular.html` con el error y el motivo escrito.

### Reversión por tipo (`MovimientoInventario.aplicarReversionEnLote`)

| Tipo | Efecto en el lote |
| --- | --- |
| `ENTRADA` | `lote.descontarExistencias(cantidad)` (se rechaza si ya se consumió parcial o totalmente) |
| `SALIDA_VENTA`, `BAJA_VENCIMIENTO`, `BAJA_DANO`, `BAJA_OTRO` | `lote.reponerExistencias(cantidad)` |
| `ANULACION` | se rechaza: no es anulable |

`anular(motivo, responsable)` valida, revierte y **solo entonces** marca; si algo lanza, nada queda marcado.

### Datos (V7)

`V7__anulacion_movimientos.sql` agrega a `movimiento_inventario`: `anulado`, `motivo_anulacion`, `fecha_anulacion`, `usuario_anulacion_id` (FK a `usuario`) y el CHECK `ck_movimiento_anulacion`: vigente ⇒ los tres campos vacíos; anulado ⇒ los tres llenos. Los movimientos existentes quedan vigentes. `application.properties` no cambia (`ddl-auto=none`: el esquema lo crea Flyway).

---

## CU-08-HU-02 — Consistencia en anulaciones (issue #16)

### Alcance

Cuatro criterios de aceptación que se suman a HU-01 sin modificar su estructura:

1. **Doble anulación rechazada con contexto** — el mensaje indica cuándo y por quién se anuló.
2. **Anulación de entrada que dejaría el lote en negativo** — mensaje explicativo con cantidades; nada cambia.
3. **Reevaluación de alerta de vencimiento** — tras reponer existencias se recalcula la alerta del lote.
4. **Consultas de consumo y ventas excluyen los movimientos anulados**.

### Criterio 1 — Mensaje de doble anulación

`MovimientoInventario.validarAnulable()` cambia el texto del mensaje:

```
Este movimiento ya fue anulado el 04/11/2026 a las 09:30 por Freddy Herrera.
```

Formato: `dd/MM/yyyy 'a las' HH:mm` con `DateTimeFormatter`. Si los datos de anulación fueran nulos (dato inconsistente), cae al mensaje genérico «Este movimiento ya fue anulado.» sin lanzar `NullPointerException`.

La vista `movimientos/anular.html` muestra, cuando el movimiento está anulado, la fecha, la hora, el nombre del responsable y el motivo (ya cargados por `buscarPorId` vía `left join fetch`).

### Criterio 2 — No dejar inventario en negativo

Nuevo método privado `validarQueLaReversionNoDejeInventarioNegativo()`, primera línea de `aplicarReversionEnLote()`. Solo actúa en `ENTRADA`:

```
No se puede anular esta entrada de {producto}: ingresó {cantidad} unidades al lote
y hoy solo quedan {disponible}, así que el lote quedaría en -{faltante}.
Primero anula o corrige las salidas y bajas que ya consumieron esas unidades.
```

Las salidas y bajas siempre reponen: nunca generan saldo negativo.

**Razonamiento**: el stock del producto es la suma de sus lotes; si ningún lote queda en negativo, el stock tampoco.

### Criterio 3 — Reevaluación de alerta de vencimiento

`AnulacionService.reevaluarAlertas(Lote lote, LocalDate hoy)` reemplaza el cuerpo vacío:

```java
// CU-08-HU-02, criterio 3
lote.evaluarAlertaVencimiento(hoy).ifPresent(alertaRepository::guardar);
```

Se llama siempre, después de guardar lote y movimiento. `Lote.evaluarAlertaVencimiento` es idempotente:

- Lote que quedó sin existencias → cierra sus alertas, no crea ninguna.
- Lote que volvió al plazo de aviso → crea alerta nueva (`VENCIDO` o `PROXIMO_A_VENCER`) y cierra las que ya no aplican.
- Lote fuera del plazo (sin fecha o muy lejano) → no crea ninguna.

### Criterio 4 — Consultas que excluyen los movimientos anulados

Los movimientos anulados **no** deben contar como ventas en el consumo ni en el historial semanal. Los cambios son:

| Punto de cambio | Qué se agrega |
| --- | --- |
| `ProductoService.calcularConsumoReciente` | `.filter(MovimientoInventario::estaVigente)` antes de sumar |
| `SugeridoService.calcularConsumoReciente` (privado) | ídem |
| `MovimientoRepository.listarVentasPorProductoEnRango` (default) | `.filter(MovimientoInventario::estaVigente)` |
| `MovimientoRepositoryJpa.listarVentasPorProductoEnRango` (JPQL) | `and m.anulado = false` |

**No se tocan** (siguen mostrando todos, incluidos anulados): `MovimientoService.historialDeProducto`, `AnulacionService.buscar`, `listarPorProducto`, `buscarPorProductoYFecha` y la vista `historial.html`.

**Grep de otros usos de SALIDA_VENTA y listarPorProducto en src/main**: `SalidaService` usa `SALIDA_VENTA` solo al crear el movimiento (no para sumarlo). `EntradaService` y `MovimientoService` usan `listarPorProducto` para mostrar el historial completo, no para sumar consumo. No hay otros lugares que cuenten salidas sin excluir anulados.

### No incluye

- Migración V8 (no se necesita: HU-02 no agrega columnas).
- Cambios en firmas, constructores ni rutas de HU-01.
- Contra-movimientos ni filas `ANULACION`.

### Puntos de extensión (todos resueltos en HU-02)

- `MovimientoInventario.validarAnulable()` ✅ — mensaje con fecha y responsable.
- `MovimientoInventario.aplicarReversionEnLote()` ✅ — validación previa de inventario negativo.
- `AnulacionService.reevaluarAlertas(Lote, LocalDate)` ✅ — llama a `evaluarAlertaVencimiento`.
