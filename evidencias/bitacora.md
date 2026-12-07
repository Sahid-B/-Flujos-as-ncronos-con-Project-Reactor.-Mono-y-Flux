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
- **Resultado esperado del árbol:** `reactor-core:jar:3.8.9:compile` y `reactor-test:jar:3.8.9:test` (predicción 2).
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
