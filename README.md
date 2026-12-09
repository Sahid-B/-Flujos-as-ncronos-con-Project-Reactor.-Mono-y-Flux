# Laboratorio 2.2: Flujos asíncronos con Project Reactor

## Datos generales

| Campo | Valor |
|---|---|
| Asignatura | Programación Avanzada |
| Práctica | Laboratorio 2.2: Flujos asíncronos con Project Reactor |
| Estudiante | Sahid Bosquez |
| NRC | 32808 |
| Docente | Ing. John Javier Cruz Garzón, Mgtr. |
| Fecha | Desarrollo: 06/12/2026 – 07/12/2026 · Entrega: 09/12/2026 |
| Repositorio | https://github.com/Sahid-B/-Flujos-as-ncronos-con-Project-Reactor.-Mono-y-Flux |

## Requisitos y comandos

- Java 21 (Eclipse Temurin 21.0.13), Apache Maven 3.9.11.
- Reactor 3.8.9 (`reactor-bom` 2025.0.9), `reactor-test`, JUnit 5.11.4.

Desde la raíz del proyecto, en PowerShell:

```powershell
# Pruebas (8 pruebas: 7 de la guía + 1 del reto opcional)
mvn test

# Escenarios con traza
mvn -q compile exec:java "-Dexec.args=EXITO"
mvn -q compile exec:java "-Dexec.args=ERROR"
mvn -q compile exec:java "-Dexec.args=CANCELACION"
mvn -q compile exec:java "-Dexec.args=RECUPERACION"   # reto opcional

# Demostración de señales (Fase 2)
mvn -q compile exec:java "-Dexec.mainClass=ec.edu.espe.pa.reactivo.Demostracion"
```

> En PowerShell los argumentos `-D...` van entre comillas; si no, PowerShell corta el argumento en el primer punto.
> En el `pom.xml`, `exec-maven-plugin` usa `<mainClass>${exec.mainClass}</mainClass>` con `App` como valor por defecto, para que `-Dexec.mainClass` pueda elegir otra clase (si se escribe la clase fija, le gana a `-D`).

## Bitácora resumida

La bitácora completa está en `evidencias/bitacora.md`.

| Punto de control | Predicción | Lo observado | Diferencias y cómo se resolvieron |
|---|---|---|---|
| 1. Proyecto y prueba de humo | Java 21, Reactor 3.8.x, BUILD SUCCESS | Java 21.0.13, Reactor 3.8.9, 1 prueba OK | Maven no estaba instalado y luego usaba Java 25: se instaló Maven 3.9.11 y Temurin 21 y se configuró `JAVA_HOME`. `-Dincludes` necesitaba comillas en PowerShell. |
| 2. Demostración | "Mono definido" antes que `onSubscribe`; dato del Mono en `parallel-N` | Se cumplió; `onSubscribe` en el hilo de `exec:java` | `exec:java` ejecutaba `App`: se cambió el pom a `${exec.mainClass}`. Con `take(3)` también se observó cancelación (la guía decía que no). |
| 3. Modelo y traza | `INC-002 - EN_PROCESO`, nulos rechazados, columnas alineadas | Se cumplió (t = 0 y 1 ms) | — |
| 4. Consulta simulada | 0 líneas sin suscribirse; resultado ~200 ms después en `parallel-N` | Se cumplió (219 ms y 211 ms) | El primer inicio salió en t = 100 ms por la carga inicial de Reactor; lo que importa es la diferencia. |
| 5. concatMap vs flatMap | concatMap: 0/200/400/600 ms en orden; flatMap: todo junto, sin orden | Se cumplió; flatMap entregó INC-003, INC-001, INC-002 | La primera ejecución con flatMap no tenía el cambio guardado; se repitió. |
| 6. Escenarios | Error sin INC-003; cancelación sin INC-002 ni FINALIZACION | Se cumplió; CANCELACION antes que CONSUMIDOR_CANCELA | — |
| 7. Pruebas | 7 pruebas OK; la mutación rompe éxito y cancelación | 7 OK; la mutación rompió 3 (también la de error) | Se agregó a la prueba de cancelación la comprobación de `CANCELACION` en la traza para detectar la falta de `doOnCancel`. |
| Reto opcional (RECUPERACION) | Con `onErrorResume` dentro de `concatMap`, INC-002 se reemplaza por `NO_DISPONIBLE`, se consulta INC-003 y el flujo completa | Se cumplió: `NO_DISPONIBLE` en 529 ms, INC-003 en 741 ms, `FINALIZACION` y ninguna línea `ERROR`; `mvn test` con 8 pruebas OK | — |

## Descripción de la solución

```
src/main/java/ec/edu/espe/pa/reactivo/
├── modelo/      EstadoIncidencia (enum), Incidencia (record con resumen())
├── traza/       Traza
├── servicio/    ModoSimulacion, ServicioIncidencias
├── flujo/       FlujoResumenes
├── Demostracion.java
└── App.java
```

- **`Incidencia` / `EstadoIncidencia`:** el record valida que `id` y `estado` no sean nulos y `resumen()` devuelve `ID - ESTADO`. El enum evita estados mal escritos.
- **`Traza`:** arma cada línea con `escenario | evento | id | t | hilo | detalle`. El tiempo se mide con el `Scheduler` (`reloj.now()`), no con `System.currentTimeMillis()`, para que en las pruebas use el reloj virtual. Guarda las líneas en una `CopyOnWriteArrayList` porque se escriben desde varios hilos.
- **`ServicioIncidencias`:** `consultar(id)` devuelve `Mono<Incidencia>`: `Mono.delay(200 ms).flatMap(tick -> buscar(id)).doOnSubscribe(INICIO_CONSULTA)`. `buscar(id)` siempre devuelve un Mono (`Mono.just` o `Mono.error`), nunca lanza con `throw`. En modo `FALLO_INC_002`, INC-002 falla con `IllegalStateException("Consulta fallida: INC-002")`.
- **`FlujoResumenes`:** `resumenes()` = `Flux.fromIterable(IDS).concatMap(servicio::consultar).map(Incidencia::resumen)` más `doOnSubscribe`, `doOnNext`, `doOnComplete`, `doOnError` y `doOnCancel`. Devuelve el Flux **sin suscribirse**; los `doOn*` están al final del método para quedar aguas arriba del consumidor y ver su cancelación. Para el reto opcional, `resumenesConRecuperacion()` aplica `onErrorResume` solo al `Mono` de INC-002, dentro de `concatMap`, y lo reemplaza por la línea `INC-002 - NO_DISPONIBLE`.
- **`App`:** el consumidor. Elige el escenario por argumento, se suscribe con un `BaseSubscriber` (que puede llamar a `cancel()` en `hookOnNext`) y espera en `main` con un `CountDownLatch` con tiempo máximo, porque los hilos `parallel-N` son demonio.
- **Cómo se simula la demora sin bloquear:** `Mono.delay` programa un aviso en `Schedulers.parallel()` y libera el hilo de inmediato; cuando el aviso llega, `flatMap` busca la incidencia. No hay `Thread.sleep()`, `block()` ni `blockLast()` en la canalización. Las únicas esperas están en `App`, en el borde del programa.

## Trazas

Las trazas completas, con las líneas clave marcadas al final de cada archivo, están en `evidencias/`.

**Éxito (`traza-exito.txt`):** las tres consultas se ejecutan una tras otra; cada `INICIO_CONSULTA` sale justo después del dato anterior (347 y 555 ms), los datos llegan cada ~200 ms (346, 554, 760 ms) y el flujo termina con `FINALIZACION` y `CONSUMIDOR_COMPLETA` (761 ms). `MAIN_LIBRE` sale 3 ms después del primer inicio.

**Error (`traza-error.txt`):** INC-001 llega bien (313 ms); INC-002 empieza y 219 ms después aparecen `ERROR` (`IllegalStateException: Consulta fallida: INC-002`) y `CONSUMIDOR_ERROR`. No hay ninguna línea de INC-003 ni `FINALIZACION`: `onError` es terminal.

**Cancelación (`traza-cancelacion.txt`):** el consumidor recibe INC-001 (302 ms) y cancela; aparecen `CANCELACION` (302 ms) y después `CONSUMIDOR_CANCELA` (303 ms). En los 600 ms siguientes (`FIN_OBSERVACION` en 907 ms) no llega nada: no se inicia INC-002 y no hay `FINALIZACION`.

**Recuperación, reto opcional (`traza-recuperacion.txt`):** INC-001 llega en 316 ms; la consulta de INC-002 falla y `onErrorResume` la reemplaza: aparecen `RECUPERACION` (528 ms, *Consulta fallida: INC-002*) y el dato `INC-002 - NO_DISPONIBLE` (529 ms). Enseguida empieza INC-003 (530 ms), que llega en 741 ms, y el flujo termina con `FINALIZACION` y `CONSUMIDOR_COMPLETA`, sin ninguna línea `ERROR`.

## Pruebas

Todas usan `StepVerifier.withVirtualTime` con el flujo construido dentro del proveedor y `verify(TIEMPO_MAXIMO)` (2 s), salvo `definirLaConsultaNoLaEjecuta`, que no se suscribe.

| Clase | Prueba | Resultado esperado | Obtenido |
|---|---|---|---|
| ReactorDisponibleTest | `reactorYReactorTestEstanDisponibles` | A, B y onComplete | ✅ Pasa |
| ServicioIncidenciasTest | `laDemoraIniciaAlSuscribirseYDura200Ms` | Nada durante 199 ms; INC-001 a los 200 ms y onComplete | ✅ Pasa |
| ServicioIncidenciasTest | `enModoDePruebaInc002FallaDespuesDeSuDemora` | Nada durante 199 ms; IllegalStateException "Consulta fallida: INC-002" a los 200 ms | ✅ Pasa |
| ServicioIncidenciasTest | `definirLaConsultaNoLaEjecuta` | La traza sigue vacía sin suscripción | ✅ Pasa |
| FlujoResumenesTest | `exitoEmiteLasTresLineasEnOrdenYCompleta` | Las tres líneas en orden, cada 200 ms, y onComplete | ✅ Pasa |
| FlujoResumenesTest | `errorEnInc002SePropagaYNoSeEmiteInc003` | INC-001, luego IllegalStateException con el mensaje exacto; la traza no menciona INC-003 | ✅ Pasa |
| FlujoResumenesTest | `cancelacionTrasLaPrimeraLineaLlegaALaFuente` | INC-001 y cancelación; la sonda confirma suscripción y cancelación; la traza tiene CANCELACION y no INICIO de INC-002 | ✅ Pasa |
| FlujoResumenesTest | `recuperacionReemplazaInc002YCompleta` (reto opcional) | INC-001, `INC-002 - NO_DISPONIBLE` e INC-003, cada una a los 200 ms, y onComplete; la traza tiene RECUPERACION y ninguna línea ERROR | ✅ Pasa |

**Resultado de `mvn test`:** al cerrar la Fase 7 (`capturas/fig35_Ejecucion_final.png`, 07/12/2026), `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS. Después de agregar el reto opcional (`capturas/fig40_mvn_test_8_pruebas.png`, 08/12/2026 18:18), `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS. `evidencias/mvn-test.txt` se volvió a generar el 08/12/2026 a las 18:49 con el reto incluido, así que también muestra las 8 pruebas.

**Rupturas a propósito (paso 7.5):**

| Cambio | Pruebas que fallaron | Mensaje |
|---|---|---|
| Mensaje "Consulta fallida" → "Consulta errada" | `errorEnInc002...`, `enModoDePrueba...` | `expected: <Consulta fallida: INC-002> but was: <Consulta errada: INC-002>` |
| Quitar `doOnCancel` | `cancelacionTrasLaPrimeraLinea...` | `doOnCancel debe registrar CANCELACION ==> expected: <true> but was: <false>` |
| Demora 200 → 100 ms | `laDemoraIniciaAlSuscribirse...`, `enModoDePrueba...` | `expected no event: onNext(Incidencia[id=INC-001, estado=ABIERTA])` |

Con la demora en 100 ms, las pruebas de `FlujoResumenesTest` siguieron pasando porque calculan su espera a partir de `ServicioIncidencias.DEMORA`; las del servicio, con 199 ms fijos, sí lo detectaron.

**Mutación manual (paso 7.6, concatMap → flatMap):** `Tests run: 7, Failures: 3`. Fallaron `exitoEmite...` (*Unexpected completion during a no-event expectation*), `cancelacion...` (*No debe iniciarse la consulta de INC-002*) y también `errorEnInc002...` (*Unexpected error during a no-event expectation*), porque con flatMap INC-002 empieza en t = 0 y falla a los 200 ms. Al restaurar concatMap vuelven a pasar las 7.

## Evidencias

Todas están en la carpeta `evidencias/`. Las capturas (`evidencias/capturas/figNN_*.png`) muestran la terminal o el IDE con el proyecto `lab22-reactor-bosquez`.

**Fecha y hora de las evidencias.** Todas las capturas de la terminal muestran la fecha y la hora del sistema (reloj de Windows y, desde la Fase 2, el comando `Get-Date` o la línea `Finished at` de Maven):

| Fase | Capturas de terminal | Fecha y hora |
|---|---|---|
| 1 | `fig03`–`fig05` (`mvn -v`, árbol, `mvn test`) | 06/12/2026, 20:18–20:19 |
| 2 | `fig09`–`fig11` (Demostración, `take`, `git log`) | 07/12/2026, 18:31–18:32 |
| 3 | `fig15` (main temporal) | 07/12/2026, 18:38 |
| 4 | `fig19` (main temporal) | 07/12/2026, 18:44 |
| 5 | `fig22`–`fig23` (concatMap y flatMap) | 07/12/2026, 19:10–19:11 |
| 6 | `fig25`–`fig27` (EXITO, ERROR, CANCELACION) | 07/12/2026, 20:03–20:05 |
| 7 | `fig30`–`fig35` (`mvn test`, rupturas y mutación) | 07/12/2026, 20:42–20:47 |
| Reto opcional | `fig36`–`fig40` (código, ejecución RECUPERACION y `mvn test` con 8 pruebas) | 08/12/2026, 18:16–18:18 |

Las capturas de las fases 2 a 7 se repitieron el 07/12/2026 para cumplir el punto 12 de la guía. Al ser una nueva ejecución, los milisegundos y el número de hilo varían un poco respecto a las salidas originales del 06/12/2026, guardadas en los archivos `.txt` de `evidencias/`, en las que se basan las tablas y el análisis de este README; el comportamiento observado es el mismo. Las fechas de cada fase también se comprueban con `git-log.txt` y la bitácora.

| Evidencia obligatoria | Dónde está |
|---|---|
| a) `mvn -v`, árbol de dependencias de Reactor y estructura del proyecto | `capturas/fig03_mvn_v.png`, `capturas/fig04_Arbol_de_dependencias.png`, `capturas/fig01_*.png`, `estructura-proyecto.txt` |
| b) `ServicioIncidencias` con la demora de 200 ms y el modo `FALLO_INC_002` | `src/main/.../servicio/ServicioIncidencias.java`, `capturas/fig17_*.png`, `fase4-consulta.txt` |
| c) `FlujoResumenes` con `concatMap`, `map` y los cinco `doOn*` | `src/main/.../flujo/FlujoResumenes.java`, `capturas/fig20_*.png` |
| d) Las tres trazas | `traza-exito.txt`, `traza-error.txt`, `traza-cancelacion.txt` (con las líneas clave marcadas al final); reto opcional: `traza-recuperacion.txt` |
| e) Resultado de `mvn test` | `mvn-test.txt` (8 pruebas, 08/12/2026 18:49), `capturas/fig35_Ejecucion_final.png` (7 pruebas); con el reto: `capturas/fig40_mvn_test_8_pruebas.png` |
| f) Pruebas que fallan durante la mutación manual | `capturas/fig34_Mutacion_con_flatMap.png` (y rupturas del paso 7.5 en `fig31`–`fig33`) |
| g) README con el análisis y los comandos | Este archivo |
| h) Historial de commits | `git-log.txt` (ver también la sección siguiente) |
| i) Salida de la Demostración y de los main temporales | `demostracion.txt`, `fase3-modelo-traza.txt`, `fase4-consulta.txt`, `fase5-concatmap.txt`, `fase5-flatmap.txt` |
| j) Bitácora de desarrollo | `bitacora.md` |
| Informe de práctica de laboratorio (plantilla oficial) | `Informe_Practica_Laboratorio_2_2_Bosquez.docx` |
| Reto opcional (RECUPERACION) | `traza-recuperacion.txt`, `capturas/fig36`–`fig40` |

## Historial de commits

```
51b6312  2026-12-08 18:53  versión final del trabajo
14b2058  2026-12-07 21:29  pasos finales de la tarea
9db5a32  2026-12-07 15:35  fase8: evidencias, README final y entrega
55f3560  2026-12-06 22:54  fase7: pruebas con StepVerifier
7b096ab  2026-12-06 22:32  fase6: escenarios con trazas
872ef31  2026-12-06 20:50  fase5: flujo de resúmenes con concatMap
adb33da  2026-12-06 20:42  fase2: README con pregunta de análisis 1 y árbol de dependencias
26a6051  2026-12-06 20:12  fase4: consulta simulada con Mono.delay
813aae9  2026-12-06 19:52  fase3: modelo y traza
fffbc30  2026-12-06 19:49  fase3: modelo y traza
aac6759  2026-12-06 19:34  fase2: bitácora, evidencias y limpieza de PruebaTake
b73a3e7  2026-12-06 19:31  fase2: demostración de señales
a4290fe  2026-12-06 19:21  fase1: proyecto Maven con Reactor y prueba de humo
```

Hay al menos un commit por fase. El commit `adb33da` (README de la Fase 2) se hizo después del de la Fase 4 porque el README se creó más tarde; el segundo commit de la Fase 3 agregó la bitácora. La Fase 8 se cierra con el commit `fase8: evidencias, README final y entrega`. Después, `14b2058` guardó los ajustes finales de la tarea y `51b6312` agregó el reto opcional (escenario RECUPERACION), el informe de práctica y `mvn-test.txt` con 8 pruebas. La lista se tomó de `git log` el 08/12/2026 y coincide con el historial de GitHub; el commit que guarda esta actualización del README es posterior y por eso no aparece en ella.

## Reto opcional: escenario RECUPERACION

**Qué se hizo.** En `FlujoResumenes` se agregó `resumenesConRecuperacion()`, que es igual a `resumenes()` salvo por el `concatMap`: para cada id se crea `servicio.consultar(id).map(Incidencia::resumen)` y, **solo si el id es INC-002**, a ese `Mono` se le aplica `onErrorResume`, que registra `RECUPERACION` en la traza y devuelve `Mono.just("INC-002 - NO_DISPONIBLE")`. `App` tiene el cuarto escenario `RECUPERACION` (modo `FALLO_INC_002`), y `FlujoResumenesTest` tiene la prueba `recuperacionReemplazaInc002YCompleta`.

```powershell
mvn -q compile exec:java "-Dexec.args=RECUPERACION"
```

**Resultado** (`evidencias/traza-recuperacion.txt`): INC-001 en 316 ms; `RECUPERACION` en 528 ms con *Consulta fallida: INC-002*; `INC-002 - NO_DISPONIBLE` en 529 ms; INC-003 empieza en 530 ms y llega en 741 ms; `FINALIZACION` y `CONSUMIDOR_COMPLETA` en 741 ms. No hay ninguna línea `ERROR`. La prueba verifica con tiempo virtual las tres líneas cada 200 ms y `expectComplete()`, y `mvn test` pasa con 8 pruebas.

**Por qué ahora el flujo completa.** `onErrorResume` está **dentro** de `concatMap`, aplicado al `Mono` de la consulta de INC-002. El error de esa consulta se reemplaza ahí mismo por un valor normal, así que el `Mono` interno termina con `onNext("INC-002 - NO_DISPONIBLE")` y `onComplete`. Para `concatMap` es una consulta que terminó bien: emite su línea, se suscribe a la consulta de INC-003 y, cuando la fuente se agota, el flujo termina con `onComplete`. El `onError` nunca llega al flujo principal, por eso `doOnError` no registra nada.

**Diferencia con capturar el error después de `concatMap`.** Si el `onErrorResume` se pusiera después de `concatMap`, sobre el flujo completo, el error de INC-002 ya habría llegado al flujo principal. `onError` es terminal: `concatMap` termina y no se suscribe a INC-003. `onErrorResume` solo podría reemplazar la señal de error por otro publicador, por ejemplo una línea por defecto o un flujo vacío, pero INC-003 no se consultaría nunca. En resumen, dentro de `concatMap` se recupera **una consulta** y el flujo sigue; después de `concatMap` se recupera **el flujo ya terminado** y se pierde lo que faltaba.

## Preguntas de análisis

### 1. ¿Por qué definir un Mono o un Flux no ejecuta su código? ¿En qué momento y en qué hilo ocurre cada señal?

Mono y Flux son perezosos: al escribir `Mono.delay(...).map(...).doOnSubscribe(...)` o `Flux.just(...).map(...).doOnNext(...)` solo se arma la descripción de la canalización. Nada se ejecuta, ni siquiera empieza a contar la demora, hasta que alguien llama a `subscribe`. Por eso, en la `Demostracion`, `Mono definido; todavía no hay suscripción` se imprimió antes que `onSubscribe`, y en la Fase 4 la traza tenía 0 líneas después de llamar a `consultar(id)` sin suscribirse.

Salida de la `Demostracion` (`evidencias/demostracion.txt`):

```
Mono definido; todavía no hay suscripción
onSubscribe en ec.edu.espe.pa.reactivo.Demostracion.main()
main sigue libre mientras corre la demora
onNext 10
onNext 20
onError falla en 3
Recibido: hola desde parallel-1
```

Momento y hilo de cada señal:

- **onSubscribe:** ocurre en el instante en que se llama a `subscribe`, en el hilo que se suscribe. Aquí es el hilo del `main` (con `exec:java` se llama `ec.edu.espe.pa.reactivo.Demostracion.main()`).
- **onNext y onError del Flux:** `Flux.just` no tiene demora ni cambia de hilo, así que `onNext 10`, `onNext 20` y `onError falla en 3` se emiten de inmediato en el mismo hilo del `main`, durante la llamada a `subscribe`. Después de `onError` no hay más datos ni `onComplete`.
- **onNext del Mono:** `Mono.delay` programa un aviso para 200 ms después de la suscripción en `Schedulers.parallel()`. El dato llega en el hilo `parallel-1`, cuando `main` ya siguió adelante (por eso `main sigue libre...` aparece antes que `Recibido`).
- En la Fase 4 se vio lo mismo con la traza: `INICIO_CONSULTA` (doOnSubscribe) y `MAIN_LIBRE` en el hilo del `main` con 1 a 3 ms de diferencia, y el resultado unos 200 ms después en `parallel-1` / `parallel-2`.

### 2. ¿Por qué concatMap conserva el orden de las consultas? Compare con flatMap y explique qué prueba detecta la diferencia.

`concatMap` convierte cada identificador en una consulta (un `Mono` interno) y se suscribe a ellas **una por una**: la consulta siguiente empieza recién cuando la anterior terminó. Funciona como una fila con una sola ventanilla, así que los resultados salen en el mismo orden en que entraron los identificadores. `flatMap`, en cambio, se suscribe a todas las consultas a la vez y entrega cada resultado cuando termina, sin esperar a las demás, por lo que no garantiza el orden.

Tiempos obtenidos (modo NORMAL, `evidencias/fase5-concatmap.txt` y `evidencias/fase5-flatmap.txt`):

| Evento | concatMap | flatMap |
|---|---|---|
| INICIO_CONSULTA INC-001 | 92 ms | 88 ms |
| INICIO_CONSULTA INC-002 | 308 ms (después del dato de INC-001) | 92 ms |
| INICIO_CONSULTA INC-003 | 520 ms (después del dato de INC-002) | 92 ms |
| Datos emitidos | INC-001 (307), INC-002 (520), INC-003 (722) | INC-003 (314), INC-001 (314), INC-002 (315) |
| FINALIZACION | 723 ms | 315 ms |

Con `concatMap` las consultas avanzan de ~200 en ~200 ms y el orden es INC-001, INC-002, INC-003. Con `flatMap` las tres empiezan juntas, los tres datos llegan unos 220 ms después, todo termina en 315 ms y en esta ejecución el orden salió INC-003, INC-001, INC-002.

**Qué prueba detecta la diferencia:** la prueba de éxito `exitoEmiteLasTresLineasEnOrdenYCompleta` (Fase 7). Con tiempo virtual exige `expectNoEvent(199 ms)` entre cada dato: con `flatMap` INC-002 e INC-003 llegarían a los 200 ms junto con INC-001, así que el `expectNoEvent` falla. También falla la prueba de cancelación, porque con `flatMap` aparece `INICIO_CONSULTA` de INC-002 antes de que llegue la primera línea.

### 3. ¿En qué se distinguen la cancelación y la finalización normal?

| | Finalización normal (`traza-exito.txt`) | Cancelación (`traza-cancelacion.txt`) |
|---|---|---|
| Quién la provoca | La fuente: ya no hay más datos | El consumidor: ya no quiere más datos |
| Señal | `onComplete` | `cancel` |
| Sentido | Baja de la fuente al consumidor | Sube del consumidor a la fuente |
| Eventos en la traza | `FINALIZACION` (doOnComplete) y luego `CONSUMIDOR_COMPLETA` (hookOnComplete), en 761 ms, después de los tres datos | `CONSUMIDOR_RECIBE` de INC-001, luego `CANCELACION` (doOnCancel, 302 ms) y `CONSUMIDOR_CANCELA` (hookOnCancel, 303 ms) |
| Datos recibidos | Los tres | Solo INC-001 |

En la finalización normal la señal baja: primero la ve `doOnComplete` dentro de `resumenes()` y después el consumidor. En la cancelación la señal sube: el consumidor llama a `cancel()` en `hookOnNext`, la cancelación viaja hacia la fuente y la ve `doOnCancel`, que está aguas arriba; recién después se ejecuta `hookOnCancel`. Por eso `CANCELACION` aparece antes que `CONSUMIDOR_CANCELA`.

Después de cancelar no hay `onComplete` porque la cancelación no es una forma de terminar de la fuente: la fuente deja de trabajar porque nadie quiere más datos, y ya no envía ninguna señal terminal (ni `onComplete` ni `onError`). Además, `concatMap` no se suscribe a la consulta de INC-002, por eso no aparece su `INICIO_CONSULTA`, y durante los 600 ms de observación (`FIN_OBSERVACION` en 907 ms) no llegó nada más.

### 4. ¿Qué indican los tiempos y los hilos de las trazas? ¿Por qué un cambio de hilo no demuestra por sí solo que una espera es no bloqueante, y qué evidencia sí lo respalda?

**Tiempos:** en la traza de éxito los datos llegan en 346, 554 y 760 ms, es decir, cada ~200 ms, y cada `INICIO_CONSULTA` aparece justo después del dato anterior. Eso muestra la demora de 200 ms por consulta y que `concatMap` las ejecuta una tras otra (unos 640 ms en total). Los primeros ~80–120 ms de cada traza son la carga inicial de Reactor en la JVM, no parte de la demora.

**Hilos:** `SUSCRIPCION`, el primer `INICIO_CONSULTA` y `MAIN_LIBRE` ocurren en el hilo del `main` (`ec.edu.espe.pa.reactivo.App.main()`, el nombre que le da `exec:java`). Todo lo que pasa después de una demora llega en un hilo `parallel-N`, porque `Mono.delay` usa `Schedulers.parallel()`. Cada consulta siguiente se inicia en el mismo hilo que entregó el dato anterior.

**Por qué el cambio de hilo no basta:** que una señal llegue en otro hilo solo dice dónde se ejecutó, no si alguien quedó detenido esperando. Si `consultar` usara `Thread.sleep(200)` dentro de un `subscribeOn(Schedulers.parallel())`, también veríamos `parallel-N` en la traza, pero ese hilo estaría bloqueado durante la espera.

**Evidencia de que no hay bloqueo en este proyecto:**
- `MAIN_LIBRE` aparece apenas 3–4 ms después del primer `INICIO_CONSULTA` (124 ms en éxito), antes de cualquier dato: `subscribe` devolvió el control a `main` de inmediato.
- En la canalización no hay `Thread.sleep()`, `block()`, `blockFirst()` ni `blockLast()`; la demora se hace solo con `Mono.delay`, que programa un aviso y libera el hilo. Las únicas esperas (`CountDownLatch.await` y la ventana de 600 ms de la cancelación) están en `App`, en el borde del programa y fuera de la canalización.
- En las pruebas con tiempo virtual (Fase 7), 600 ms de demoras se verifican sin esperarlos realmente, algo imposible si la espera dependiera de un hilo dormido.

## Preguntas de evaluación

### ¿Qué diferencia hay entre Mono y Flux, y por qué la consulta devuelve `Mono<Incidencia>` mientras el resumen devuelve `Flux<String>`?

`Mono` emite como máximo un valor y luego termina (o falla); `Flux` emite una secuencia de cero o más valores y luego termina (o falla). Consultar una incidencia por su id produce a lo sumo un resultado, por eso `consultar(id)` devuelve `Mono<Incidencia>`. El resumen recorre las tres incidencias y produce una línea por cada una, es decir, una secuencia, por eso `resumenes()` devuelve `Flux<String>`.

### ¿Por qué `Mono.delay` no bloquea un hilo mientras `Thread.sleep()` sí lo hace? ¿Qué ocurriría con los hilos `parallel-N` si usara `Thread.sleep()` dentro de la canalización?

`Mono.delay` no espera: programa una tarea en `Schedulers.parallel()` para dentro de 200 ms y devuelve el control de inmediato; mientras tanto ningún hilo está ocupado. `Thread.sleep(200)` deja el hilo actual detenido sin hacer nada durante 200 ms. `Schedulers.parallel()` tiene tantos hilos como núcleos del procesador; si cada consulta durmiera uno de esos hilos, con varias consultas a la vez se ocuparían todos y el resto del trabajo reactivo (otros temporizadores, otros flujos) quedaría esperando. Además, en las pruebas con tiempo virtual un `Thread.sleep` no se puede adelantar con `thenAwait`, así que las pruebas tardarían de verdad o fallarían.

### ¿Por qué, en el escenario de error, no se emite una línea para INC-003? ¿Qué cambiaría si aplicara `onErrorResume` dentro de `concatMap` o después de él?

Porque `onError` es una señal terminal: cuando la consulta de INC-002 falla, `concatMap` propaga el error hacia abajo y cancela el resto, así que nunca se suscribe a la consulta de INC-003 (en la traza no hay ni `INICIO_CONSULTA` de INC-003).
- **`onErrorResume` dentro de `concatMap`** (aplicado al `Mono` de cada consulta, por ejemplo `concatMap(id -> servicio.consultar(id).onErrorResume(e -> ...))`): el error de INC-002 se reemplaza por un valor alternativo (por ejemplo `INC-002 - NO_DISPONIBLE`) dentro de esa consulta; `concatMap` ve una consulta que terminó bien y sigue con INC-003, y el flujo completa con `onComplete`.
- **`onErrorResume` después de `concatMap`:** el error ya terminó el flujo principal; `onErrorResume` solo cambia la señal de error por otro publicador (un valor por defecto o un flujo vacío), pero INC-003 tampoco se consulta, porque `concatMap` ya fue cancelado.

### ¿Por qué `doOnCancel` debe ubicarse aguas arriba del punto donde el consumidor deja de solicitar datos? Dé un ejemplo en el que no se ejecute.

La cancelación viaja del consumidor hacia la fuente, así que solo la ven los operadores que están entre la fuente y el punto donde se cancela. Si `doOnCancel` queda aguas abajo de ese punto, la señal nunca pasa por él. Ejemplo de la Demostración:

```java
Flux.just("A", "B", "C")
    .take(1)
    .doOnCancel(() -> System.out.println("nunca se imprime"))
    .subscribe(System.out::println);
```

`take(1)` cancela hacia arriba (hacia `Flux.just`), pero hacia abajo envía `onComplete`, así que el `doOnCancel` que está después nunca se ejecuta. Por eso en `FlujoResumenes` los `doOn*` están dentro de `resumenes()`, aguas arriba de `App` o de la prueba que cancela.

### ¿Qué ventajas ofrece `StepVerifier.withVirtualTime` frente a esperar en tiempo real, y por qué el flujo debe construirse dentro del proveedor?

Con tiempo virtual, `thenAwait` adelanta un reloj simulado en lugar de esperar: las 600 ms de demoras de un escenario se verifican en milisegundos (`FlujoResumenesTest` completo tardó menos de medio segundo, entre 0.33 y 0.42 s según la ejecución), y los tiempos son exactos y repetibles (en las trazas de las pruebas salen 0, 200, 400 y 600 ms justos), así que las pruebas no dependen de la carga de la máquina. Además permite verificar que "no pasa nada" durante 199 ms con `expectNoEvent`.

El flujo debe construirse dentro del proveedor porque `withVirtualTime` reemplaza los `Schedulers` por el reloj virtual justo antes de llamar al proveedor. `Mono.delay` y la `Traza` toman `Schedulers.parallel()` al crearse: si se crean fuera, usan el reloj real, `thenAwait` no los adelanta y la prueba se queda esperando hasta el `TIEMPO_MAXIMO`.

### ¿Qué confirma `PublisherProbe.assertWasCancelled()` que no confirma `thenCancel()` por sí solo?

`thenCancel()` solo es la acción del verificador: cancela su suscripción y termina el script, pero no comprueba nada sobre la fuente. `assertWasCancelled()` confirma que la señal de cancelación **llegó** al publicador envuelto por la sonda, es decir, que subió por la cadena hasta el flujo de `resumenes()`. Aun así, la sonda está fuera de `resumenes()`: no prueba que el `doOnCancel` interno se ejecutó. Por eso la prueba también comprueba que la traza tenga `CANCELACION` (paso 7.5: al quitar `doOnCancel`, la sonda seguía pasando y solo falló esa comprobación).

## Análisis

- **Por qué concatMap conserva el orden:** se suscribe a una consulta a la vez y solo pide la siguiente cuando termina la anterior. Lo muestran las trazas (cada `INICIO_CONSULTA` justo después del dato anterior) y lo comprueba la prueba de éxito con `expectNoEvent`; con flatMap el orden se rompió y la prueba falló.
- **Cancelación vs. finalización normal:** la finalización es `onComplete`, la decide la fuente y baja; la cancelación es `cancel`, la decide el consumidor y sube. Después de cancelar no hay `onComplete` ni `onError`.
- **Tiempos e hilos:** los datos llegan cada ~200 ms en hilos `parallel-N` y `main` queda libre 3–4 ms después del primer `INICIO_CONSULTA`. Un cambio de hilo por sí solo no prueba que no se bloquee (un `Thread.sleep` en `parallel` también mostraría `parallel-N`); lo prueban `MAIN_LIBRE`, la ausencia de llamadas bloqueantes en la canalización y que las pruebas con tiempo virtual pasen sin esperar.

## Reflexión personal

 

Lo que más me costó fue preparar el entorno en la Fase 1: Maven no estaba instalado y, cuando lo instalé, usaba Java 25 en lugar de Java 21, así que tuve que instalar el JDK 21 y configurar `JAVA_HOME`. También me confundió que PowerShell cortara los argumentos `-D` en el punto si no van entre comillas.

El error que más me enseñó fue el de la Fase 5: ejecuté el experimento "con flatMap" sin haber guardado el cambio y obtuve la misma salida que con concatMap. Al comparar los tiempos me di cuenta de que algo no cuadraba, y eso me hizo entender de verdad la diferencia: con flatMap las tres consultas empiezan juntas y el orden se pierde. Algo parecido pasó con `take(3)`, que sí canceló aunque la guía decía que no.

La próxima vez escribiría las predicciones en la bitácora justo antes de cada ejecución, tomaría las capturas en pantalla completa desde el principio y revisaría que el archivo esté guardado antes de ejecutar un experimento.

## Conclusiones

- Mono y Flux son perezosos: definirlos solo describe la canalización; la ejecución, incluida la demora, empieza al suscribirse.
- `Mono.delay` permite simular latencia sin bloquear hilos; `main` quedó libre en pocos milisegundos en todos los escenarios.
- `concatMap` garantiza que las consultas se ejecuten en orden y una a la vez; `flatMap` las ejecuta en paralelo y no garantiza el orden.
- `onComplete`, `onError` y `cancel` son señales distintas: las dos primeras bajan desde la fuente y son terminales; la cancelación sube desde el consumidor y detiene el trabajo pendiente.
- La posición de los `doOn*` determina qué observan.
- Las pruebas con `StepVerifier` y tiempo virtual verifican el comportamiento en milisegundos y de forma repetible, y la mutación manual demostró que detectan un cambio de `concatMap` por `flatMap`.

## Recomendaciones

- Devolver el `Flux` o el `Mono` sin suscribirse; la suscripción le corresponde al consumidor.
- Simular la latencia con `Mono.delay` y dejar cualquier espera bloqueante solo en el borde del programa.
- Elegir el operador según el requisito: `concatMap` para orden y secuencia, `flatMap` para concurrencia, `flatMapSequential` para concurrencia con orden de salida.
- Ubicar los `doOn*` a propósito y, en las pruebas, comprobar los efectos internos (como la traza) además de lo que ve la sonda.
- Probar siempre con tiempo virtual y un tiempo máximo de verificación, y romper el código a propósito para confirmar que las pruebas fallan cuando deben.
- En PowerShell, escribir entre comillas los argumentos `-D...` de Maven.

## Registro de uso de inteligencia artificial

La IA se utilizó de forma acotada como apoyo para entender mensajes de error, revisar ideas sobre los operadores de Reactor y orientar dudas puntuales del entorno, con una ayuda leve en la construcción del código y sin escribir la solución por mí. Todas las pruebas, trazas y capturas corresponden a mis propias ejecuciones locales.

| Campo | Detalle |
|---|---|
| **Objetivo** | Aclarar mensajes de error (Maven, JDK 21, argumentos `-D` en PowerShell), revisar ideas sobre `Mono`/`Flux` y validar criterios de prueba. |
| **Prompt relevante** | Consultas puntuales de revisión y depuración, por ejemplo: *"revisa si la fase 2 está de manera correcta"* y preguntas sobre el error de PowerShell con `-Dincludes` / `-Dexec.mainClass` sin comillas y cómo verificar la cancelación en `StepVerifier`. |
| **Sugerencia aplicada** | Poner entre comillas los argumentos `-D...` en PowerShell, configurar `<mainClass>${exec.mainClass}</mainClass>` en `pom.xml`, apuntar `JAVA_HOME` al JDK 21 y agregar en `FlujoResumenesTest` (`cancelacionTrasLaPrimeraLineaLlegaALaFuente`) la comprobación de `"CANCELACION"` en la traza además de `PublisherProbe`. |
| **Cómo la verificaste** | Con `mvn -v` (confirmó Java 21), ejecutando `mvn exec:java` en `Demostracion` y `App` (revisando `traza-exito.txt`, `traza-error.txt`, `traza-cancelacion.txt` y `traza-recuperacion.txt`) y corriendo `mvn test` (8 pruebas en verde: `FlujoResumenesTest`, `ServicioIncidenciasTest` y `ReactorDisponibleTest`). Además, en el paso 7.5 quité temporalmente `doOnCancel` y comprobé que `cancelacionTrasLaPrimeraLineaLlegaALaFuente` fallaba por la aserción sobre la traza. |
| **Cambio que hiciste tú** | Instalé y configuré Maven 3.9.11 y JDK 21, escribí y ajusté el código en `ec.edu.espe.pa.reactivo`, realicé la mutación manual de `concatMap` por `flatMap` para comparar tiempos y orden, integré la verificación de traza en los tests, repetí las capturas con fecha/hora del sistema, redacté las conclusiones y gestioné los commits en Git. |
| **Sugerencia descartada o limitación** | Se descartó depender solo de `PublisherProbe.assertWasCancelled()` porque envuelve la fuente desde afuera y no detecta si falta el `doOnCancel` interno de `FlujoResumenes`. También se descartó la predicción inicial de que `take(3)` no cancelaba al comprobar `cancelación observada` en ejecución real, y la primera captura de `flatMap` por haberse corrido sin guardar el archivo. La IA no puede ejecutar Maven localmente, por lo que cada resultado se validó en mi equipo. |

