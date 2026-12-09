# Bitácora de desarrollo

- **Estudiante:** Sahid Bosquez
- **NRC:** 32808
- **Fecha de inicio:** 2026-12-06

## Fase 1. Preparación del proyecto

### 2026-12-06 19:00 - Pasos 1.1 a 1.3
- **Qué hice:** creé el proyecto Maven `lab22-reactor-bosquez` (groupId `ec.edu.espe.pa`), la carpeta `evidencias` con esta bitácora, configuré el `pom.xml` (Java 21, `reactor-bom` 2025.0.9, `reactor-core`, `reactor-test`, `junit-jupiter` 5.11.4, surefire 3.5.2 y exec-maven-plugin 3.5.0) y escribí la prueba de humo `ReactorDisponibleTest`.

### 2026-12-06 19:08 - Predicción del punto de control 1
1. `mvn -v` va a mostrar Java 21, ya que es el JDK que instalé.
2. `reactor-core` va a salir en versión 3.8.x, porque el BOM 2025.0.9 trae esa versión.
3. `mvn test` va a pasar con BUILD SUCCESS, porque el Flux emite A y B y luego finaliza.

### 2026-12-06 19:10 - Paso 1.4: verificación del entorno
- **Qué ocurrió (1):** `mvn -v` respondió "El término 'mvn' no se reconoce". Maven no estaba instalado.
  - **Solución:** descargué Apache Maven 3.9.11 y agregué su carpeta `bin` al PATH del usuario.
- **Qué ocurrió (2):** `mvn -v` ya funcionaba, pero mostraba **Java 25** (`JAVA_HOME` apuntaba a `jdk-25`). Mi predicción 1 no se cumplió: tener un JDK instalado no garantiza que Maven lo use; Maven usa el que indica `JAVA_HOME`. Además, revisé y en realidad no tenía el JDK 21 instalado.
  - **Solución:** instalé Eclipse Temurin JDK 21 con `winget` y configuré `JAVA_HOME` hacia él.
- **Resultado:** `mvn -v` muestra Apache Maven 3.9.11 y Java 21.0.13.1 (Eclipse Adoptium).

### 2026-12-06 19:17 - Árbol de dependencias y prueba de humo
- **Qué ocurrió (1):** `mvn dependency:tree` y `mvn test` fallaron con "there is no POM in this directory", porque los ejecuté desde la carpeta superior.
  - **Solución:** entré al proyecto con `cd lab22-reactor-bosquez`.
- **Qué ocurrió (2):** `mvn dependency:tree -Dincludes=io.projectreactor` falló con `Unknown lifecycle phase ".projectreactor"`. PowerShell separa el argumento en el punto.
  - **Solución:** escribir el argumento entre comillas: `mvn dependency:tree "-Dincludes=io.projectreactor"`.
- **Resultado del árbol** (ejecutado con comillas, 20:14): `io.projectreactor:reactor-core:jar:3.8.9:compile` y `io.projectreactor:reactor-test:jar:3.8.9:test`, BUILD SUCCESS. La predicción 2 se cumplió: el BOM 2025.0.9 fija Reactor en la versión 3.8.9.
- **Resultado de `mvn test`:** `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` y BUILD SUCCESS. La predicción 3 se cumplió.
- **Versiones obtenidas:** Java 21.0.13.1 (Temurin), Maven 3.9.11, Reactor 3.8.9 (BOM 2025.0.9), JUnit 5.11.4.
- **Commit:** `fase1: proyecto Maven con Reactor y prueba de humo`.

## Fase 2. Demostración: Mono, Flux, suscripción y señales

### 2026-12-06 19:25 - Paso 2.1: predicción antes de ejecutar `Demostracion`
- Primero saldrá `Mono definido; todavía no hay suscripción`, porque definir el Mono no ejecuta nada.
- Después `onSubscribe en main`, porque la suscripción se hace desde el hilo main.
- Luego `main sigue libre mientras corre la demora`, porque `subscribe` no espera los 200 ms.
- Después `onNext 10`, `onNext 20` y `onError falla en 3`, todo en main, porque `Flux.just` no tiene demora. No saldrá `onComplete`.
- Al final, unos 200 ms después, `Recibido: hola desde parallel-1`, en un hilo `parallel-N` de `Mono.delay`.

### 2026-12-06 19:27 - Ejecución de `Demostracion`
- **Qué ocurrió (1):** el comando `mvn -q compile exec:java "-Dexec.mainClass=ec.edu.espe.pa.reactivo.Demostracion"` falló con "An exception occurred while executing the Java class. ec.edu.espe.pa.reactivo.App". El `<mainClass>` escrito fijo en la configuración del plugin le ganaba al `-Dexec.mainClass` de la línea de comandos, y la clase `App` todavía no existe.
  - **Solución:** en el `pom.xml` agregué la propiedad `<exec.mainClass>ec.edu.espe.pa.reactivo.App</exec.mainClass>` y en el plugin cambié a `<mainClass>${exec.mainClass}</mainClass>`. Así `App` queda por defecto y `-D` lo puede reemplazar.
- **Salida obtenida** (guardada en `evidencias/demostracion.txt`):
  ```
  Mono definido; todavía no hay suscripción
  onSubscribe en ec.edu.espe.pa.reactivo.Demostracion.main()
  main sigue libre mientras corre la demora
  onNext 10
  onNext 20
  onError falla en 3
  Recibido: hola desde parallel-1
  ```
- **Comparación con la predicción:** el orden coincidió. La diferencia fue el nombre del hilo de `onSubscribe`: no salió `main` sino `ec.edu.espe.pa.reactivo.Demostracion.main()`, porque `exec:java` ejecuta el `main` en un hilo propio que nombra con la clase. Sigue siendo el hilo que llama a `subscribe`, no un hilo de Reactor.
- **Nota:** la primera vez el archivo `demostracion.txt` quedó con las tildes dañadas (`todavÝa`) por la codificación de la consola; lo corregí a UTF-8.

### 2026-12-06 19:28 - ¿Por qué `Mono definido` aparece antes que `onSubscribe`?
Un Mono es perezoso: la declaración con `Mono.delay(...).map(...).doOnSubscribe(...)` solo arma la canalización, no la ejecuta. Por eso el `println` de "Mono definido" se ejecuta primero. La señal `onSubscribe` recién ocurre cuando se llama a `subscribe(...)`, más abajo en el `main`, y en ese momento también empieza a contar la demora de 200 ms. `main sigue libre` aparece antes de `Recibido`, lo que muestra que `subscribe` no detuvo a main mientras corría la demora; el dato llega luego en `parallel-1`.

### 2026-12-06 19:29 - Paso 2.2: prueba de `take` con `doOnCancel`
- **Predicción:** la variante a) (doOnCancel antes de `take(1)`) imprime la cancelación; la b) (doOnCancel después de `take(1)`) no, porque aguas abajo de `take` solo llega `onComplete`. Con `take(3)` no debería cancelarse nada, porque la fuente tiene exactamente 3 datos.
- **Salida obtenida:**
  ```
  === a) doOnCancel ANTES de take(1) ===
  A
  cancelación observada
  === b) doOnCancel DESPUÉS de take(1) ===
  A
  === c) variante a) con take(3) ===
  A
  B
  C
  cancelación observada
  ```
- **Variante que imprimió la cancelación:** la a). `take(1)` recibe A, deja de pedir datos y envía `cancel` hacia la fuente; como `doOnCancel` está aguas arriba de `take`, lo observa. En la b) `doOnCancel` está aguas abajo de `take`: hacia el consumidor `take` envía `onComplete`, no `cancel`, así que nunca se imprime.
- **Qué pasó con `take(3)`:** mi predicción y la de la guía no se cumplieron: **sí** apareció "cancelación observada". `take(n)` cancela la fuente en cuanto recibe el dato número n, sin esperar a que la fuente envíe su propio `onComplete`. Con 3 datos, al recibir C `take` ya llegó a su límite, cancela aguas arriba y luego completa hacia el consumidor. La cancelación no se evita aunque la fuente estuviera por terminar; para que no haya cancelación, `take(n)` tendría que ser mayor que la cantidad de datos (por ejemplo, `take(4)`), y entonces el flujo terminaría por el `onComplete` de la fuente.
- Borré la clase temporal `PruebaTake.java` al terminar.

### 2026-12-06 19:31 - Punto de control 2
- `evidencias/demostracion.txt` guardado.
- **Commit:** `fase2: demostración de señales`.
- Respondí en el README la pregunta de análisis 1.

## Fase 3. Modelo de dominio y registro de trazas

### 2026-12-06 19:36 - Pasos 3.1 y 3.2: modelo y traza
- **Qué hice:** creé el enum `EstadoIncidencia` (ABIERTA, EN_PROCESO, CERRADA) y el record `Incidencia`. En el constructor compacto validé con `Objects.requireNonNull` que ni el `id` ni el `estado` sean nulos, y `resumen()` devuelve `id + " - " + estado`.
- Creé la clase `Traza`. En `registrar` calculo el tiempo relativo con `reloj.now(TimeUnit.MILLISECONDS) - inicio`, tomo el nombre del hilo con `Thread.currentThread().getName()`, armo la línea con `String.formatted` (`t=%4d ms` para que los tiempos queden alineados), escribo un guion si el id es `null`, agrego `| detalle=...` cuando hay detalle, y guardo la línea en una `CopyOnWriteArrayList` antes de imprimirla.
- **Por qué el reloj es un Scheduler y no `System.currentTimeMillis()`:** en las pruebas con tiempo virtual, `thenAwait` adelanta el reloj de Reactor y no el reloj real; si midiera con el reloj real los tiempos de la traza no tendrían sentido en las pruebas.
- **Por qué `CopyOnWriteArrayList`:** las señales llegan desde varios hilos (`main` y `parallel-N`); con un `ArrayList` se podrían perder líneas o aparecer `ConcurrentModificationException`.

### 2026-12-06 19:45 - Paso 3.3: predicción antes de ejecutar el main temporal
- `resumen()` de INC-002 imprimirá `INC-002 - EN_PROCESO`.
- Las dos incidencias con id o estado nulo no se podrán construir y mostrarán los mensajes "El id es obligatorio" y "El estado es obligatorio".
- Las dos líneas de traza tendrán las mismas columnas, con `t` cercano a 0 ms porque se registran seguidas, y el hilo será el del `main`, porque no hay ningún `Mono.delay` que cambie de hilo.

### 2026-12-06 19:48 - Resultado del main temporal (`PruebaFase3`)
```
INC-002 - EN_PROCESO
No se pudo construir: El id es obligatorio
No se pudo construir: El estado es obligatorio
escenario=PRUEBA | evento=SUSCRIPCION | id=- | t=   0 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase3.main()
escenario=PRUEBA | evento=DATO_EMITIDO | id=INC-001 | t=   1 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase3.main() | detalle=INC-001 - ABIERTA
```
- **Comparación:** se cumplió la predicción. Las dos líneas tienen las mismas columnas (escenario, evento, id, t, hilo), `t` no disminuye (0 ms y luego 1 ms) y el id nulo aparece como guion. El hilo vuelve a llamarse con el nombre de la clase porque `exec:java` ejecuta el `main` en su propio hilo.
- Eliminé la clase temporal `PruebaFase3.java`.

### 2026-12-06 19:49 - Punto de control 3
- `new Incidencia("INC-002", EstadoIncidencia.EN_PROCESO).resumen()` devuelve `INC-002 - EN_PROCESO`; una incidencia con id o estado nulo no se puede construir; la traza muestra columnas alineadas.
- **Commit:** `fase3: modelo y traza`.

## Fase 4. Consulta simulada con Mono y demora no bloqueante

### 2026-12-06 19:55 - Paso 4.1: estructura del servicio
- **Qué hice:** creé el enum `ModoSimulacion` (NORMAL, FALLO_INC_002) y la clase `ServicioIncidencias` con las constantes `DEMORA` (200 ms) e `ID_QUE_FALLA` ("INC-002"), el mapa `DATOS` con las tres incidencias y el constructor. Compilé con `mvn -q compile` sin errores.

### 2026-12-06 19:58 - Paso 4.2: `buscar(id)`
- Tres casos, devolviendo siempre un Mono y nunca usando `throw`:
  1. Modo `FALLO_INC_002` e id igual a `INC-002`: `Mono.error(new IllegalStateException("Consulta fallida: " + id))`.
  2. El id existe en `DATOS`: `Mono.just(incidencia)`.
  3. El id no existe: `Mono.error(new NoSuchElementException(...))`.
- **Por qué `Mono.error` y no `throw`:** así el error viaja como señal `onError` dentro del flujo y le llega al consumidor; con `throw` la excepción saldría fuera de la canalización.

### 2026-12-06 20:00 - Paso 4.3: ¿por qué `buscar(id)` va dentro de `flatMap` y no antes de `Mono.delay`?
Si llamara a `buscar(id)` antes de `Mono.delay`, la búsqueda se haría en el momento de llamar a `consultar(id)`, sin esperar los 200 ms y aunque nadie se suscribiera; en el modo de fallo el error se crearía antes de la demora. Dentro de `flatMap`, `buscar(id)` se ejecuta recién cuando `Mono.delay` emite su aviso, es decir, 200 ms después de la suscripción. Además, `Mono.just(DATOS.get(id))` evalúa su argumento de inmediato y falla si el valor es `null`.
- **Código:** `Mono.delay(DEMORA).flatMap(tick -> buscar(id)).doOnSubscribe(s -> traza.registrar("INICIO_CONSULTA", id))`.

### 2026-12-06 20:05 - Punto de control 4: predicción antes de ejecutar el main temporal
- Sin suscribirse, la traza tendrá 0 líneas porque el Mono es perezoso.
- Al suscribirse, `INICIO_CONSULTA` y `MAIN_LIBRE` saldrán en el hilo del main con t cercano a 0 ms, porque `subscribe` no espera la demora.
- Unos 200 ms después llegará `RECIBIDO INC-001 - ABIERTA` (modo NORMAL) o `ERROR IllegalStateException: Consulta fallida: INC-002` (modo FALLO), en un hilo `parallel-N`.

### 2026-12-06 20:10 - Resultado del main temporal (`PruebaFase4`)
```
[NORMAL] líneas de traza sin suscribirse: 0
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-001 | t= 100 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase4.main()
escenario=NORMAL | evento=MAIN_LIBRE | id=- | t= 103 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase4.main()
escenario=NORMAL | evento=RECIBIDO | id=INC-001 | t= 319 ms | hilo=parallel-1 | detalle=INC-001 - ABIERTA
[FALLO] líneas de traza sin suscribirse: 0
escenario=FALLO | evento=INICIO_CONSULTA | id=INC-002 | t=   0 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase4.main()
escenario=FALLO | evento=MAIN_LIBRE | id=- | t=   1 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase4.main()
escenario=FALLO | evento=ERROR | id=INC-002 | t= 211 ms | hilo=parallel-2 | detalle=IllegalStateException: Consulta fallida: INC-002
```
- **Comparación:** se cumplió casi todo. Sin suscribirse no hubo ninguna línea; `INICIO_CONSULTA` y `MAIN_LIBRE` salieron en el hilo del main; el resultado y el error llegaron en `parallel-1` y `parallel-2`.
- **Diferencia:** en el caso NORMAL `INICIO_CONSULTA` salió en t = 100 ms y no cerca de 0. La traza se creó antes de la primera suscripción y ese tiempo lo consumió la JVM cargando por primera vez las clases de Reactor y arrancando `Schedulers.parallel()`. Lo importante es la diferencia: el dato llegó 219 ms después del inicio de la consulta (319 − 100), así que la demora de 200 ms se contó desde la suscripción. En el caso FALLO, con todo ya cargado, los tiempos fueron 0, 1 y 211 ms, como esperaba.
- `MAIN_LIBRE` aparece justo después de `INICIO_CONSULTA` (3 ms y 1 ms después) y mucho antes del resultado: `subscribe` no bloqueó a main mientras corría la demora.
- Eliminé la clase temporal `PruebaFase4.java`.

### 2026-12-06 20:11 - Cierre de la fase
- **Commit:** `fase4: consulta simulada con Mono.delay`.

## Fase 5. Flujo de resúmenes con concatMap, map y trazas

### 2026-12-06 20:22 - Paso 5.1: cadena base
- **Qué hice:** creé `FlujoResumenes` con la lista `IDS` (INC-001, INC-002, INC-003). En `resumenes()` armé `Flux.fromIterable(IDS).concatMap(servicio::consultar).map(Incidencia::resumen)` y compilé. El método devuelve el Flux sin suscribirse: el consumidor decide cuándo suscribirse y cuándo cancelar.

### 2026-12-06 20:25 - Paso 5.2: operadores de observación (predicción de cada uno)
- `doOnSubscribe` → observa `onSubscribe`; registra `SUSCRIPCION` una sola vez, en el hilo que se suscribe (main), antes de cualquier dato.
- `doOnNext` → observa cada `onNext`; registra `DATO_EMITIDO` con el id y la línea, cada vez que una consulta termina (en un hilo `parallel-N`).
- `doOnComplete` → observa `onComplete`; registra `FINALIZACION` una vez, después del último dato, si no hubo error.
- `doOnError` → observa `onError`; registra `ERROR` con el tipo y el mensaje. En modo NORMAL no debería aparecer.
- `doOnCancel` → observa `cancel`, que viaja del consumidor a la fuente. En este experimento no debería aparecer porque nadie cancela.
- Los coloqué al final de `resumenes()` para que queden aguas arriba del consumidor y puedan ver su cancelación.

### 2026-12-06 20:30 - Paso 5.3: predicción del experimento del orden
- **concatMap:** INICIO INC-001 al suscribirse; cada `INICIO_CONSULTA` siguiente justo después del `DATO_EMITIDO` anterior; datos a unos 200, 400 y 600 ms del inicio; orden INC-001, INC-002, INC-003.
- **flatMap:** los tres `INICIO_CONSULTA` casi al mismo tiempo al suscribirse; los tres datos unos 200 ms después, en un orden que no está garantizado.

### 2026-12-06 20:43 - Resultado con concatMap (`evidencias/fase5-concatmap.txt`)
```
escenario=NORMAL | evento=SUSCRIPCION | id=- | t=  88 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-001 | t=  92 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=MAIN_LIBRE | id=- | t=  95 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-001 | t= 307 ms | hilo=parallel-1 | detalle=INC-001 - ABIERTA
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-002 | t= 308 ms | hilo=parallel-1
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-002 | t= 520 ms | hilo=parallel-2 | detalle=INC-002 - EN_PROCESO
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-003 | t= 520 ms | hilo=parallel-2
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-003 | t= 722 ms | hilo=parallel-3 | detalle=INC-003 - CERRADA
escenario=NORMAL | evento=FINALIZACION | id=- | t= 723 ms | hilo=parallel-3
```
- Se cumplió: cada `INICIO_CONSULTA` aparece justo después del `DATO_EMITIDO` anterior (307 → 308 ms, 520 → 520 ms), en el mismo hilo `parallel-N` que entregó el dato anterior. Los datos llegan cada ~200 ms (307, 520, 722) y en orden. Desde el primer inicio hasta la finalización pasan unos 630 ms (723 − 92): tres consultas de 200 ms una detrás de otra.
- Los ~90 ms iniciales vuelven a ser la carga de Reactor en la JVM (como en la Fase 4); lo que importa son las diferencias.
- No aparecieron `ERROR` ni `CANCELACION`, como esperaba.

### 2026-12-06 20:44 - Problema con el experimento de flatMap
- La primera ejecución "con flatMap" dio exactamente el mismo patrón que concatMap (INC-002 empezaba en 309 ms). El cambio no estaba guardado cuando ejecuté.
- **Solución:** cambié la línea 24 a `.flatMap(servicio::consultar)`, verifiqué el archivo y volví a ejecutar.

### 2026-12-06 20:46 - Resultado con flatMap (`evidencias/fase5-flatmap.txt`)
```
escenario=NORMAL | evento=SUSCRIPCION | id=- | t=  82 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-001 | t=  88 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-002 | t=  92 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=INICIO_CONSULTA | id=INC-003 | t=  92 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=MAIN_LIBRE | id=- | t=  92 ms | hilo=ec.edu.espe.pa.reactivo.PruebaFase5.main()
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-003 | t= 314 ms | hilo=parallel-3 | detalle=INC-003 - CERRADA
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-001 | t= 314 ms | hilo=parallel-3 | detalle=INC-001 - ABIERTA
escenario=NORMAL | evento=DATO_EMITIDO | id=INC-002 | t= 315 ms | hilo=parallel-3 | detalle=INC-002 - EN_PROCESO
escenario=NORMAL | evento=FINALIZACION | id=- | t= 315 ms | hilo=parallel-3
```
- Se cumplió la predicción: con flatMap las tres consultas empezaron casi a la vez (88–92 ms, todas en el hilo del main) y los tres datos llegaron juntos unos 220 ms después. El flujo terminó en 315 ms en lugar de 723 ms.
- **El orden se rompió:** llegó primero INC-003, luego INC-001 y luego INC-002. flatMap entrega cada dato cuando su consulta termina, y como las tres terminan casi al mismo tiempo, el orden depende de qué temporizador se procesa primero.
- Los tres datos salen en `parallel-3`: flatMap no deja que dos hilos emitan a la vez hacia abajo; el hilo que entra último encuentra los otros resultados en cola y los entrega todos.
- Al terminar volví a poner `.concatMap(servicio::consultar)` en la línea 24 y eliminé la clase temporal `PruebaFase5.java`.

### 2026-12-06 20:47 - Punto de control 5
- Con concatMap cada `INICIO_CONSULTA` aparece después del `DATO_EMITIDO` anterior y los tiempos crecen de ~200 en ~200 ms. Guardé las dos salidas en la bitácora (y en `evidencias/fase5-concatmap.txt` y `evidencias/fase5-flatmap.txt`).
- Respondí en el README la pregunta de análisis 2.
- **Commit:** `fase5: flujo de resúmenes con concatMap`.

## Fase 6. Ejecución de los tres escenarios con trazas

### 2026-12-06 20:50 - Pasos 6.1 a 6.3: clase App
- **Qué hice:** creé `App`, que recibe el escenario como argumento, arma el flujo y se suscribe con un `BaseSubscriber`.
  - **6.1:** en el `switch` agregué `ERROR` (modo `FALLO_INC_002`) y `CANCELACION` (modo `NORMAL`, cancelando tras la primera línea).
  - **6.2:** `hookOnComplete` registra `CONSUMIDOR_COMPLETA` y `hookOnError` registra `CONSUMIDOR_ERROR` con el mensaje de la excepción.
  - **6.3:** en `hookOnNext`, si `cancelarTrasPrimera` es verdadero, llamo a `cancel()`; `hookOnCancel` registra `CONSUMIDOR_CANCELA`.
  - `hookFinally` libera el `CountDownLatch` al completar, al fallar o al cancelar. `main` espera con tiempo máximo de 5 s, en el borde del programa y fuera de la canalización.
- **Por qué main espera:** los hilos `parallel-N` son hilos demonio; si `main` terminara enseguida, la JVM se cerraría antes de que lleguen las señales.

### 2026-12-06 20:52 - Predicción de los escenarios
- **EXITO:** igual que la traza de referencia: SUSCRIPCION, INICIO INC-001 y MAIN_LIBRE en main; luego, cada ~200 ms, DATO_EMITIDO y CONSUMIDOR_RECIBE de cada incidencia seguidos del INICIO de la siguiente; al final FINALIZACION y CONSUMIDOR_COMPLETA.
- **ERROR – líneas que espero:** DATO_EMITIDO y CONSUMIDOR_RECIBE de INC-001, INICIO_CONSULTA de INC-002 y, unos 200 ms después, ERROR y CONSUMIDOR_ERROR con "Consulta fallida: INC-002".
- **ERROR – líneas que NO deberían aparecer:** nada de INC-003 (ni INICIO ni DATO), ni FINALIZACION ni CONSUMIDOR_COMPLETA.
- **CANCELACION – líneas que espero:** DATO_EMITIDO y CONSUMIDOR_RECIBE de INC-001, CANCELACION, CONSUMIDOR_CANCELA y FIN_OBSERVACION unos 600 ms después.
- **CANCELACION – líneas que NO deberían aparecer:** INICIO_CONSULTA de INC-002, cualquier dato de INC-002 o INC-003, FINALIZACION ni CONSUMIDOR_COMPLETA.

### 2026-12-06 20:54 - Ejecución de EXITO (`evidencias/traza-exito.txt`)
- Comando: `mvn -q compile exec:java "-Dexec.args=EXITO" | Tee-Object evidencias/traza-exito.txt`
- **Resultado:** tiene la forma de la referencia. INICIO de INC-002 en 347 ms (justo después de recibir INC-001 en 346–347 ms) e INC-003 en 555 ms (después de INC-002 en 554 ms); datos en 346, 554 y 760 ms; FINALIZACION y CONSUMIDOR_COMPLETA en 761 ms en `parallel-3`. MAIN_LIBRE en 124 ms, 3 ms después del primer inicio.
- Los ~115 ms iniciales son otra vez la carga de Reactor en la JVM; las diferencias entre eventos son las que muestran las demoras de 200 ms.

### 2026-12-06 20:55 - Ejecución de ERROR (`evidencias/traza-error.txt`)
- Comando: `mvn -q compile exec:java "-Dexec.args=ERROR" | Tee-Object evidencias/traza-error.txt`
- **Resultado:** se cumplió la predicción. Llegó INC-001 (313 ms), empezó INC-002 (313 ms) y 219 ms después aparecieron ERROR (`IllegalStateException: Consulta fallida: INC-002`) y CONSUMIDOR_ERROR (`Consulta fallida: INC-002`) en `parallel-2`. No hay ninguna línea de INC-003 ni FINALIZACION: después de `onError` no se emiten más datos.

### 2026-12-06 20:56 - Ejecución de CANCELACION (`evidencias/traza-cancelacion.txt`)
- Comando: `mvn -q compile exec:java "-Dexec.args=CANCELACION" | Tee-Object evidencias/traza-cancelacion.txt`
- **Resultado:** se cumplió la predicción. Solo llegó INC-001 (CONSUMIDOR_RECIBE en 302 ms), luego CANCELACION (302 ms) y CONSUMIDOR_CANCELA (303 ms), todo en `parallel-1`. FIN_OBSERVACION salió en 907 ms (unos 600 ms después) y en esa ventana no llegó nada más.

### 2026-12-06 20:57 - Preguntas de la guía
- **¿Por qué en la cancelación no aparecen INICIO_CONSULTA de INC-002 ni FINALIZACION?** El consumidor llama a `cancel()` dentro de `hookOnNext`, mientras todavía se está entregando INC-001. Cuando la consulta de INC-001 termina, `concatMap` ya está cancelado y no se suscribe a la siguiente consulta, así que INC-002 nunca empieza. Tampoco hay FINALIZACION porque la cancelación no es una finalización: la fuente no llega a emitir `onComplete`; el flujo se detuvo por decisión del consumidor.
- **¿Por qué CANCELACION se registra antes que CONSUMIDOR_CANCELA?** `cancel()` del `BaseSubscriber` primero cancela la suscripción hacia arriba: la señal sube por la cadena y la ve el `doOnCancel` de `resumenes()` (CANCELACION). Recién después se ejecuta `hookOnCancel` del consumidor (CONSUMIDOR_CANCELA) y luego `hookFinally`.
- En la traza de error, ERROR sale antes que CONSUMIDOR_ERROR por la misma razón de posición: `doOnError` está aguas arriba del consumidor y ve la señal primero cuando baja.

### 2026-12-06 20:58 - Punto de control 6
- Tengo en `evidencias` las tres trazas generadas por mi programa, con un comentario al final de cada una que marca las líneas clave. Las convertí a UTF-8 porque `Tee-Object` las guardó en UTF-16.
- Respondí en el README las preguntas de análisis 3 y 4.
- **Commit:** `fase6: escenarios con trazas`.

## Fase 7. Pruebas automatizadas con StepVerifier y tiempo virtual

### 2026-12-06 22:36 - Paso 7.1: prueba de éxito (modelo de la guía)
- **Qué hice:** creé `FlujoResumenesTest` con el método `crearFlujo`, que arma la traza y el flujo **dentro** del proveedor de `withVirtualTime`, y copié la prueba `exitoEmiteLasTresLineasEnOrdenYCompleta`.
- **Qué comprueba cada `expectNoEvent(CASI_DEMORA)`:** que durante 199 ms de tiempo virtual no llega ninguna señal. El primero comprueba que INC-001 no llega antes de sus 200 ms. El segundo y el tercero comprueban que INC-002 e INC-003 tampoco llegan antes de tiempo, es decir, que cada consulta empezó recién cuando terminó la anterior. Luego `thenAwait(1 ms)` completa los 200 ms y `expectNext` exige la línea exacta.
- **Qué pasaría si INC-002 empezara antes de tiempo** (por ejemplo con flatMap): INC-002 llegaría a los 200 ms junto con INC-001 y el segundo `expectNoEvent` fallaría porque aparece un `onNext` cuando no debía haber eventos.

### 2026-12-06 22:38 - Pasos 7.2 a 7.4: pruebas completadas
- **7.2 (error):** avanzo 199 + 1 ms y verifico `INC-001 - ABIERTA`; avanzo otros 199 + 1 ms y con `expectErrorSatisfies` compruebo que el error es `IllegalStateException` con el mensaje exacto `Consulta fallida: INC-002`. Después compruebo que ninguna línea de la traza contiene `INC-003`.
- **7.3 (cancelación):** con un `PublisherProbe` envolviendo el flujo, avanzo hasta la primera línea, llamo a `thenCancel()` y luego compruebo con la sonda `assertWasSubscribed()` y `assertWasCancelled()`. Agregué dos comprobaciones sobre la traza: que exista `evento=CANCELACION` y que **no** exista `INICIO_CONSULTA` de INC-002.
  - **Por qué agregué la comprobación de CANCELACION:** la sonda está fuera de `resumenes()`, así que ve la cancelación aunque se quite el `doOnCancel` de dentro del método. Sin esa línea, la ruptura "quitar doOnCancel" del paso 7.5 no la detectaría ninguna prueba.
- **7.4 (servicio):** `enModoDePruebaInc002FallaDespuesDeSuDemora` sigue el modelo de la primera prueba con FALLO_INC_002 e INC-002 (199 ms sin eventos, luego el error esperado). `definirLaConsultaNoLaEjecuta` llama a `consultar("INC-001")` sin suscribirse y comprueba que la traza sigue vacía.
- **Predicción:** las 7 pruebas pasan en pocos milisegundos, porque el tiempo virtual no espera de verdad.

### 2026-12-06 22:46 - Ejecución de `mvn test`
- **Resultado:** `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS. `FlujoResumenesTest` tardó 0.333 s en esa ejecución (unos 0.4 s en las siguientes: 0.367 s en la primera versión de `mvn-test.txt` y 0.423 s en la captura final) para simular 600 ms de demoras por escenario.
- **Observación:** en las trazas que imprimen las pruebas los tiempos son exactos (t = 0, 200, 400 y 600 ms) y todo ocurre en el hilo `main`. Con `withVirtualTime`, el reloj virtual reemplaza a `Schedulers.parallel()`: `thenAwait` adelanta el reloj y ejecuta las tareas programadas en el mismo hilo de la prueba. Por eso no aparecen hilos `parallel-N` ni los ~100 ms de carga inicial.

### 2026-12-06 22:47 - Paso 7.5: romper el código a propósito (una cosa a la vez)
1. **Cambié el mensaje del error** (`"Consulta fallida: "` → `"Consulta errada: "`).
   - **Fallaron 2:** `FlujoResumenesTest.errorEnInc002SePropagaYNoSeEmiteInc003` y `ServicioIncidenciasTest.enModoDePruebaInc002FallaDespuesDeSuDemora`.
   - **Mensaje:** `expectation "expectErrorSatisfies" failed (assertion failed on exception <java.lang.IllegalStateException: Consulta errada: INC-002>): expected: <Consulta fallida: INC-002> but was: <Consulta errada: INC-002>`.
   - Restauré el mensaje.
2. **Quité `doOnCancel` de `resumenes()`.**
   - **Falló 1:** `FlujoResumenesTest.cancelacionTrasLaPrimeraLineaLlegaALaFuente`.
   - **Mensaje:** `doOnCancel debe registrar CANCELACION ==> expected: <true> but was: <false>`.
   - `assertWasCancelled()` de la sonda seguía pasando, lo que confirma por qué hacía falta la comprobación sobre la traza.
   - Restauré `doOnCancel`.
3. **Cambié la demora a 100 ms.**
   - **Fallaron 2:** `ServicioIncidenciasTest.laDemoraIniciaAlSuscribirseYDura200Ms` (`expected no event: onNext(Incidencia[id=INC-001, estado=ABIERTA])`) y `ServicioIncidenciasTest.enModoDePruebaInc002FallaDespuesDeSuDemora` (`Unexpected error during a no-event expectation: java.lang.IllegalStateException: Consulta fallida: INC-002`).
   - Las 3 pruebas de `FlujoResumenesTest` **siguieron pasando**, porque calculan `CASI_DEMORA` a partir de `ServicioIncidencias.DEMORA`, así que se ajustan solas a los 100 ms. Las que detectan el cambio son las del servicio, que tienen los 199 ms escritos a mano.
   - Restauré los 200 ms.

### 2026-12-06 22:49 - Paso 7.6: prueba de mutación (concatMap → flatMap)
- **Predicción:** deben fallar la prueba de éxito y la de cancelación.
- **Resultado:** fallaron **3** (`Tests run: 7, Failures: 3`):
  - `exitoEmiteLasTresLineasEnOrdenYCompleta`: `Unexpected completion during a no-event expectation`. Con flatMap las tres consultas empiezan juntas y todo termina a los 200 ms, cuando la prueba esperaba no recibir nada.
  - `cancelacionTrasLaPrimeraLineaLlegaALaFuente`: `No debe iniciarse la consulta de INC-002 ==> expected: <true> but was: <false>`. Con flatMap INC-002 empieza al suscribirse, antes de la primera línea.
  - `errorEnInc002SePropagaYNoSeEmiteInc003`: `Unexpected error during a no-event expectation: IllegalStateException: Consulta fallida: INC-002`. No estaba en la predicción: con flatMap INC-002 también empieza en t = 0 y falla a los 200 ms, junto con INC-001, así que el error llega cuando la prueba esperaba 199 ms sin eventos.
- Mis pruebas son suficientes: detectan la mutación. Restauré `concatMap` y comprobé que `src/main` quedó igual que en el último commit.

### 2026-12-06 22:50 - Punto de control 7
- `mvn test | Tee-Object evidencias/mvn-test.txt` → `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS (1 en `ReactorDisponibleTest`, 3 en `ServicioIncidenciasTest` y 3 en `FlujoResumenesTest`). Convertí `mvn-test.txt` a UTF-8.
- Ninguna clase usa `Thread.sleep()`, `block()` ni `blockLast()` dentro de la canalización; la única espera real es la de `App`, fuera del flujo.
- **Commit:** `fase7: pruebas con StepVerifier`.

## Fase 8. Organización de evidencias y entrega

### 2026-12-07 15:30 - Evidencias
- Copié las 35 capturas a `evidencias/capturas/`, numeradas igual que en el informe (`fig01` a `fig35`).
- Guardé en archivos las salidas de los main temporales que solo estaban en la bitácora: `fase3-modelo-traza.txt` y `fase4-consulta.txt` (las de la Demostración y la Fase 5 ya estaban).
- Agregué `git-log.txt` con el historial de commits y `estructura-proyecto.txt` con la estructura del proyecto.
- Revisé la lista de evidencias obligatorias (a–j) de la guía; en el README hay una tabla que indica dónde está cada una.

### 2026-12-07 15:35 - README final
- Completé el README con todas las secciones que pide la guía: datos generales, requisitos y comandos, bitácora resumida, descripción de la solución, trazas, pruebas (con rupturas y mutación), evidencias, historial de commits, preguntas de análisis (1–4) y de evaluación (6), análisis, reflexión personal, conclusiones, recomendaciones y registro de uso de IA.
- URL del repositorio agregada. Pendiente: revisar con mis palabras la reflexión personal y el registro de IA.

### 2026-12-07 15:40 - ZIP para Moodle
- Generé `LAB22_Bosquez_Sahid.zip` con la carpeta `lab22-reactor-bosquez/` que contiene `pom.xml`, `src/`, `evidencias/`, `README.md` y `.gitignore`, sin `target/`.
- **Verificación antes de subir:** descomprimir el ZIP en una carpeta nueva y ejecutar `mvn test` desde ahí (debe dar `Tests run: 7, Failures: 0`).
- **Commit:** `fase8: evidencias, README final y entrega`.

### 2026-12-07 18:30 - Recaptura de las evidencias de terminal (punto 12 de la guía)
- **Por qué:** en varias capturas de las fases 2 a 7 no se veía la fecha y hora del sistema.
- **Qué hice:** volví a crear temporalmente `PruebaTake`, `PruebaFase3`, `PruebaFase4` y `PruebaFase5`, ejecuté cada comando con `Get-Date;` delante y tomé las capturas en pantalla completa (se ve el reloj de Windows). Para la Fase 5 cambié temporalmente `concatMap` por `flatMap` y lo restauré; en la Fase 7 repetí las tres rupturas y la mutación, restaurando el código después de cada una.
- **Horas de las nuevas capturas (07/12/2026):** Fase 2: 18:31–18:32 · Fase 3: 18:38 · Fase 4: 18:44 · Fase 5: 19:10 (concatMap) y 19:11 (flatMap) · Fase 6: 20:03 (EXITO), 20:04 (ERROR), 20:05 (CANCELACION) · Fase 7: 20:42 (verde), 20:43, 20:44, 20:45 (rupturas), 20:46 (mutación), 20:47 (final).
- **Resultado:** el comportamiento fue el mismo que el 06/12. Cambiaron un poco los milisegundos (por ejemplo, con concatMap los datos llegaron en 615, 833 y 1056 ms, siempre ~200 ms entre uno y otro) y, con flatMap, el orden de llegada esta vez fue INC-002, INC-001, INC-003, lo que confirma otra vez que flatMap no garantiza el orden. Las rupturas y la mutación hicieron fallar las mismas pruebas.
- Actualicé las figuras del informe, `evidencias/capturas/` y los pies de figura con la nueva fecha y hora. Las salidas `.txt` originales del 06/12 se conservan sin cambios.
- Al terminar eliminé las clases temporales.

## Reto opcional. Escenario RECUPERACION

### 2026-12-08 18:10 - Implementación
- **Qué hice:** agregué a `FlujoResumenes` el método `resumenesConRecuperacion()`. Dentro de `concatMap`, para cada id se arma `servicio.consultar(id).map(Incidencia::resumen)` y, solo para INC-002, se aplica `onErrorResume`, que registra `RECUPERACION` y devuelve `INC-002 - NO_DISPONIBLE` (texto, sin tocar el enum). Los `doOn*` son los mismos que en `resumenes()`, que no cambió.
- En `App` agregué el parámetro `recuperar` a `ejecutar` y el cuarto escenario `RECUPERACION` (modo `FALLO_INC_002`); los tres escenarios anteriores siguen igual.
- En `FlujoResumenesTest` agregué `recuperacionReemplazaInc002YCompleta`, con tiempo virtual.

### 2026-12-08 18:16 - Predicción
- INC-001 llegará a los ~200 ms; INC-002 fallará, pero en lugar del error llegará `INC-002 - NO_DISPONIBLE`; después se consultará INC-003 y el flujo terminará con `onComplete` (`FINALIZACION` y `CONSUMIDOR_COMPLETA`), sin ninguna línea `ERROR`.

### 2026-12-08 18:17 - Ejecución (`evidencias/traza-recuperacion.txt`)
```
escenario=RECUPERACION | evento=SUSCRIPCION | id=- | t=  88 ms | hilo=ec.edu.espe.pa.reactivo.App.main()
escenario=RECUPERACION | evento=INICIO_CONSULTA | id=INC-001 | t=  93 ms | hilo=ec.edu.espe.pa.reactivo.App.main()
escenario=RECUPERACION | evento=MAIN_LIBRE | id=- | t=  96 ms | hilo=ec.edu.espe.pa.reactivo.App.main()
escenario=RECUPERACION | evento=DATO_EMITIDO | id=INC-001 | t= 316 ms | hilo=parallel-1 | detalle=INC-001 - ABIERTA
escenario=RECUPERACION | evento=CONSUMIDOR_RECIBE | id=INC-001 | t= 317 ms | hilo=parallel-1 | detalle=INC-001 - ABIERTA
escenario=RECUPERACION | evento=INICIO_CONSULTA | id=INC-002 | t= 319 ms | hilo=parallel-1
escenario=RECUPERACION | evento=RECUPERACION | id=INC-002 | t= 528 ms | hilo=parallel-2 | detalle=Consulta fallida: INC-002
escenario=RECUPERACION | evento=DATO_EMITIDO | id=INC-002 | t= 529 ms | hilo=parallel-2 | detalle=INC-002 - NO_DISPONIBLE
escenario=RECUPERACION | evento=CONSUMIDOR_RECIBE | id=INC-002 | t= 530 ms | hilo=parallel-2 | detalle=INC-002 - NO_DISPONIBLE
escenario=RECUPERACION | evento=INICIO_CONSULTA | id=INC-003 | t= 530 ms | hilo=parallel-2
escenario=RECUPERACION | evento=DATO_EMITIDO | id=INC-003 | t= 741 ms | hilo=parallel-3 | detalle=INC-003 - CERRADA
escenario=RECUPERACION | evento=CONSUMIDOR_RECIBE | id=INC-003 | t= 741 ms | hilo=parallel-3 | detalle=INC-003 - CERRADA
escenario=RECUPERACION | evento=FINALIZACION | id=- | t= 741 ms | hilo=parallel-3
escenario=RECUPERACION | evento=CONSUMIDOR_COMPLETA | id=- | t= 741 ms | hilo=parallel-3
```
- **Comparación:** se cumplió la predicción. El error de INC-002 se registró como `RECUPERACION` (528 ms) y enseguida llegó `NO_DISPONIBLE` (529 ms); INC-003 empezó en 530 ms y llegó en 741 ms; el flujo terminó con `FINALIZACION` y `CONSUMIDOR_COMPLETA`. No apareció ninguna línea `ERROR`. Convertí la traza a UTF-8 y marqué al final sus líneas clave.
- **Por qué completa:** `onErrorResume` está dentro de `concatMap`, sobre el `Mono` de INC-002; esa consulta termina con un valor normal, así que `concatMap` sigue con INC-003 y el error nunca llega al flujo principal. Si se pusiera después de `concatMap`, el error ya habría terminado el flujo y INC-003 no se consultaría.

### 2026-12-08 18:18 - Pruebas
- `mvn test`: `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS (4 en `FlujoResumenesTest`, 3 en `ServicioIncidenciasTest` y 1 en `ReactorDisponibleTest`). `FlujoResumenesTest` tardó 0.332 s.
- Capturas: `fig36`–`fig40` (08/12/2026, 18:16–18:18). Actualicé el README, el informe de práctica y el ZIP.

### 2026-12-08 18:49 - `mvn-test.txt` regenerado
- Volví a generar `evidencias/mvn-test.txt` con `mvn -B test | Out-File -Encoding utf8 evidencias\mvn-test.txt`, porque el archivo anterior era del cierre de la Fase 7 y mostraba 7 pruebas.
- **Resultado:** `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS (4 en `FlujoResumenesTest`, 1 en `ReactorDisponibleTest` y 3 en `ServicioIncidenciasTest`). `FlujoResumenesTest` tardó 0.352 s y la construcción 3.630 s.

### 2026-12-08 19:55 - Historial de commits actualizado
- Al revisar la entrega, `git-log.txt` y el README todavía mostraban hashes de antes de reescribir la historia (`69376a5`, `0d1ccfe`) y no incluían el último commit. Regeneré la lista con `git log`: ahora termina en `14b2058` (pasos finales de la tarea) y `51b6312` (versión final del trabajo), igual que en GitHub.
