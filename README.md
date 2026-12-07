# Laboratorio 2.2: Flujos asíncronos con Project Reactor

## Datos generales

| Campo | Valor |
|---|---|
| Asignatura | Programación Avanzada |
| Práctica | Laboratorio 2.2: Flujos asíncronos con Project Reactor |
| Estudiante | Sahid Bosquez |
| NRC | 32808 |
| Fecha | 2026-12-06 |
| Repositorio | _(pendiente: URL del repositorio en GitHub/GitLab)_ |

## Requisitos y comandos

- Java 21 (Eclipse Temurin 21.0.13), Apache Maven 3.9.11.
- Reactor 3.8.9 (`reactor-bom` 2025.0.9), JUnit 5.11.4.

```powershell
# Pruebas
mvn test

# Demostración de señales (Fase 2)
mvn -q compile exec:java "-Dexec.mainClass=ec.edu.espe.pa.reactivo.Demostracion"
```

> En PowerShell los argumentos `-D...` van entre comillas; si no, PowerShell corta el argumento en el primer punto.
> En el `pom.xml`, `exec-maven-plugin` usa `<mainClass>${exec.mainClass}</mainClass>` con `App` como valor por defecto, para que `-Dexec.mainClass` pueda elegir otra clase.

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

Con `concatMap` las consultas avanzan de ~200 en ~200 ms y el orden es INC-001, INC-002, INC-003. Con `flatMap` las tres empiezan juntas, todo termina en unos 220 ms y en esta ejecución el orden salió INC-003, INC-001, INC-002.

**Qué prueba detecta la diferencia:** la prueba de éxito `exitoEmiteLasTresLineasEnOrdenYCompleta` (Fase 7). Con tiempo virtual exige `expectNoEvent(199 ms)` entre cada dato: con `flatMap` INC-002 e INC-003 llegarían a los 200 ms junto con INC-001, así que el `expectNoEvent` falla. También falla la prueba de cancelación, porque con `flatMap` aparece `INICIO_CONSULTA` de INC-002 antes de que llegue la primera línea.
