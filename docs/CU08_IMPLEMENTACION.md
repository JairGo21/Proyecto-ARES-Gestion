# CU-08-HU-01 — Anular un movimiento de inventario

## Alcance

- Solo el **ADMINISTRADOR** anula movimientos; los demás roles ven un aviso de falta de permisos.
- Se busca el movimiento por producto y fecha (`/movimientos?productoId=…&fecha=aaaa-mm-dd`), se ven sus datos y se confirma con un motivo obligatorio.
- El original **no se elimina**: queda con `anulado = true`, motivo, fecha (hora de Bogotá) y responsable. Los anulados siguen apareciendo en el historial con la etiqueta ANULADO.
- No se crean filas `ANULACION` (el valor sigue en el enum, sin uso).
- No incluye (es de CU-08-HU-02): excluir anulados del consumo y de las ventas, mensajes explicativos de stock negativo, reevaluar alertas ni el mensaje de doble anulación con fecha y responsable.

## Rutas

- GET `/movimientos?productoId&fecha` — historial con filtro opcional por fecha, columna Estado y botón «Anular» (solo administrador, solo filas vigentes).
- GET `/movimientos/{id}/anular` — datos del movimiento y formulario del motivo.
- POST `/movimientos/{id}/anular` — anula. Éxito: redirige a `/movimientos?productoId=<producto>` con «Movimiento anulado.». Regla violada: vuelve a `anular.html` con el error y el motivo escrito.

## Reversión por tipo (`MovimientoInventario.aplicarReversionEnLote`)

| Tipo | Efecto en el lote |
| --- | --- |
| `ENTRADA` | `lote.descontarExistencias(cantidad)` (se rechaza si ya se consumió) |
| `SALIDA_VENTA`, `BAJA_VENCIMIENTO`, `BAJA_DANO`, `BAJA_OTRO` | `lote.reponerExistencias(cantidad)` |
| `ANULACION` | se rechaza: no es anulable |

`anular(motivo, responsable)` valida, revierte y **solo entonces** marca; si algo lanza, nada queda marcado.

## Datos (V7)

`V7__anulacion_movimientos.sql` agrega a `movimiento_inventario`: `anulado`, `motivo_anulacion`, `fecha_anulacion`, `usuario_anulacion_id` (FK a `usuario`) y el CHECK `ck_movimiento_anulacion`: vigente ⇒ los tres campos vacíos; anulado ⇒ los tres llenos. Los movimientos existentes quedan vigentes. `application.properties` no cambia (`ddl-auto=none`: el esquema lo crea Flyway).

## Puntos de extensión para CU-08-HU-02 (solo se agregan líneas)

- `MovimientoInventario.validarAnulable()`: HU-02 cambia el texto del mensaje.
- `MovimientoInventario.aplicarReversionEnLote()`: HU-02 agrega una validación previa al inicio.
- `AnulacionService.reevaluarAlertas(Lote, LocalDate)`: cuerpo vacío con el comentario «CU-08-HU-02, criterio 3»; el campo `AlertaRepository` se usa allí.
