# CU-01 · Lotes próximos a vencer

## CU-01-HU-01 · Consultar lotes próximos a vencer

**Alcance.** Pantalla de solo lectura con los lotes que hay que atender primero. Consultar no
modifica el stock ni el historial. Todavía no se prioriza ni se registran bajas (HU-02).

**Ruta.** `GET /vencimientos` (enlace «Próximos a vencer» en el menú).

**Regla del plazo de aviso** (`Lote.estaEnPlazoDeAviso`). Un lote aparece si tiene existencias, tiene
fecha de vencimiento y le quedan, como máximo, los días de aviso de su producto
(`Producto.diasAviso`). Los lotes que ya vencieron y conservan existencias también aparecen, con días
restantes negativos. Un lote sin fecha no aparece nunca.

**Orden.** Del vencimiento más cercano al más lejano; los ya vencidos van primero.

**Columnas.** Producto, lote (#id), fecha de vencimiento, días restantes («Vencido hace N días»,
«Vence hoy», «N días») y cantidad en existencia.

**Permisos.** `SUPERVISOR` y `ADMINISTRADOR`. El `AUXILIAR` ve un aviso de falta de permisos, no un error.

**Capas.** `VencimientoController` → `VencimientoService` (`@Transactional(readOnly = true)`) →
`LoteRepository.listarConExistenciaYVencimiento()`. La regla vive en `Lote`.

**Pruebas.** `LoteTest`, `VencimientoServiceTest`, `FilaVencimientoTest`, `VencimientoControllerTest` y una
prueba de la consulta en `PersistenciaTest`.

**Datos de prueba para validar (V2).** Aparecen el lote 3 (pan, vencido), el 4 (pan, vence mañana), el
5 (yogur, ya priorizado) y el 1 (leche, vence en 3 días). No aparecen el 7 (huevos, fuera del plazo) ni
el 8 (queso, sin fecha).

## CU-01-HU-02 · Priorizar lotes y registrar bajas

**Alcance.** Desde la misma pantalla de HU-01, el supervisor y el administrador pueden priorizar un lote
para venderlo primero y registrar la baja de una cantidad que ya no se puede vender. No incluye «quitar
prioridad» ni toca la salida de ventas (CU-04). No necesita migración: `lote.priorizado` y el tipo
`BAJA_VENCIMIENTO` ya existían.

**Rutas.**

- `POST /vencimientos/{loteId}/priorizar` → botón «Priorizar» (solo en lotes que no están priorizados).
- `POST /vencimientos/{loteId}/baja` con `cantidad` (obligatoria) y `motivo` (opcional) → mini formulario
  de cada fila.

Ambas redirigen a `/vencimientos` y dejan el resultado como mensaje: `mensajeExito` («Lote priorizado.» /
«Baja registrada.») o `error` (mensaje de la regla violada, falta de permisos o «Indica la cantidad de la
baja.»).

**Reglas (todas en `Lote`).**

- `priorizarParaVenta(hoy)`: rechaza un lote sin existencias («El lote no tiene existencias para
  priorizar.») o vencido («El lote ya venció: no se puede vender. Regístralo como baja.»); si no, llama a
  `priorizar()`. Es idempotente.
- `descontarExistencias(cantidad)` (ya existía): rechaza cantidades menores o iguales que cero y
  mayores que la existencia; si el lote llega a 0, cierra sus alertas abiertas.
- `evaluarAlertaVencimiento(hoy)`: deja las alertas de vencimiento acordes con la situación del lote
  y devuelve la alerta nueva si la creó. Si el lote sale del plazo de aviso o queda en 0, cierra sus
  alertas abiertas; si ya tiene una abierta del tipo correcto (`PROXIMO_A_VENCER` o `VENCIDO`), la conserva
  y cierra las de otro tipo; si no, cierra las abiertas y crea la del tipo que corresponde.

**Criterios de la historia.**

1. Marcar un lote como priorizado: botón «Priorizar»; la fila muestra la etiqueta «Priorizado».
2. Una baja no puede superar la existencia del lote: se rechaza sin cambiar nada.
3. Una baja confirmada descuenta del stock y queda en el historial como `MovimientoInventario` de tipo
   `BAJA_VENCIMIENTO`, con el usuario de la sesión y el motivo (si lo hubo).
4. Un lote no atendido conserva su alerta activa: priorizar no la cierra y una baja parcial tampoco. Solo
   se cierra cuando el lote se queda sin existencias o sale del plazo de aviso.

**Permisos.** `SUPERVISOR` y `ADMINISTRADOR`. Con otro rol, las dos acciones no tocan nada y avisan de la
falta de permisos.

**Capas.** `VencimientoController` → `VencimientoService` → repositorios. El servicio mantiene
`@Transactional(readOnly = true)` en la clase y declara `@Transactional` propio en `priorizar` y
`registrarBaja` (y en sus sobrecargas con `hoy`). Las alertas no se guardan en cascada: la alerta nueva se
guarda con `AlertaRepository.guardar`; cerrar una existente no necesita guardado explícito. Si una regla
falla, la transacción se revierte y no se guarda nada.

**Contratos que usan otros cambios (no renombrar).** `Lote.priorizarParaVenta()` y
`Lote.evaluarAlertaVencimiento()` (con y sin `hoy`); `VencimientoService(LoteRepository,
MovimientoRepository, AlertaRepository, UsuarioRepository)`, `priorizar(...)` y `registrarBaja(...)`;
`FilaVencimiento` con `priorizado` como último componente (se conserva el constructor de 5 argumentos).

**Pruebas.** `LoteTest` (priorizar para venta y evaluación de alertas), `VencimientoServiceTest`
(priorizar, bajas y transaccionalidad), `FilaVencimientoTest` y `VencimientoControllerTest` (permisos y
mensajes). Las pruebas con fechas usan repositorios en memoria y una fecha fija; las del controlador usan
los datos de V2 sin afirmar ids en posiciones fijas ni el estado «vencido» absoluto, porque esas fechas son
relativas a `CURRENT_DATE` de la base de datos y no a la zona de Bogotá.

**Para validar a mano (V2).** Con el supervisor: priorizar el lote 1 (leche) deja su alerta abierta y le
pone la etiqueta «Priorizado»; dar de baja 3 unidades del lote 1 baja su cantidad de 8 a 5 y agrega una
`BAJA_VENCIMIENTO` al historial; dar de baja más unidades de las que tiene se rechaza. Con el auxiliar, la
pantalla solo muestra el aviso de permisos.
