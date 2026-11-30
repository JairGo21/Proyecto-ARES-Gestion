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
