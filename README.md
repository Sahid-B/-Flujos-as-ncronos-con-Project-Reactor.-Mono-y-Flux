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
