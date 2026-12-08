package ec.edu.espe.pa.reactivo;

import ec.edu.espe.pa.reactivo.flujo.FlujoResumenes;
import ec.edu.espe.pa.reactivo.servicio.ModoSimulacion;
import ec.edu.espe.pa.reactivo.servicio.ServicioIncidencias;
import ec.edu.espe.pa.reactivo.traza.Traza;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import reactor.test.publisher.PublisherProbe;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class FlujoResumenesTest {

    private static final Duration DEMORA = ServicioIncidencias.DEMORA;      // 200 ms
    private static final Duration CASI_DEMORA = DEMORA.minusMillis(1);      // 199 ms
    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(2);    // detecta pruebas trabadas

    // Se llama DENTRO del proveedor de withVirtualTime: así Mono.delay y la traza
    // usan el reloj virtual, que reemplaza a Schedulers.parallel() durante la prueba
    private static Flux<String> crearFlujo(ModoSimulacion modo, String escenario,
                                           AtomicReference<Traza> trazaCreada) {
        Traza traza = new Traza(escenario, Schedulers.parallel());
        trazaCreada.set(traza);
        return new FlujoResumenes(new ServicioIncidencias(modo, traza), traza).resumenes();
    }

    @Test
    void exitoEmiteLasTresLineasEnOrdenYCompleta() {
        AtomicReference<Traza> traza = new AtomicReference<>();
        StepVerifier.withVirtualTime(() -> crearFlujo(ModoSimulacion.NORMAL, "EXITO", traza))
                .expectSubscription()
                .expectNoEvent(CASI_DEMORA)               // nada antes de 200 ms
                .thenAwait(Duration.ofMillis(1))
                .expectNext("INC-001 - ABIERTA")
                .expectNoEvent(CASI_DEMORA)               // INC-002 empezó cuando terminó INC-001
                .thenAwait(Duration.ofMillis(1))
                .expectNext("INC-002 - EN_PROCESO")
                .expectNoEvent(CASI_DEMORA)
                .thenAwait(Duration.ofMillis(1))
                .expectNext("INC-003 - CERRADA")
                .expectComplete()
                .verify(TIEMPO_MAXIMO);
    }

    @Test
    void errorEnInc002SePropagaYNoSeEmiteInc003() {
        AtomicReference<Traza> traza = new AtomicReference<>();
        StepVerifier.withVirtualTime(() -> crearFlujo(ModoSimulacion.FALLO_INC_002, "ERROR", traza))
                .expectSubscription()
                .expectNoEvent(CASI_DEMORA)
                .thenAwait(Duration.ofMillis(1))
                .expectNext("INC-001 - ABIERTA")
                .expectNoEvent(CASI_DEMORA)
                .thenAwait(Duration.ofMillis(1))
                .expectErrorSatisfies(e -> {
                    assertInstanceOf(IllegalStateException.class, e);
                    assertEquals("Consulta fallida: INC-002", e.getMessage());
                })
                .verify(TIEMPO_MAXIMO);
        assertTrue(traza.get().lineas().stream().noneMatch(l -> l.contains("INC-003")),
                "La traza no debe mencionar INC-003");
    }

    @Test
    void cancelacionTrasLaPrimeraLineaLlegaALaFuente() {
        AtomicReference<Traza> traza = new AtomicReference<>();
        AtomicReference<PublisherProbe<String>> sonda = new AtomicReference<>();

        StepVerifier.withVirtualTime(() -> {
                    PublisherProbe<String> probe = PublisherProbe.of(
                            crearFlujo(ModoSimulacion.NORMAL, "CANCELACION", traza));
                    sonda.set(probe);
                    return probe.flux();
                })
                .expectSubscription()
                .expectNoEvent(CASI_DEMORA)
                .thenAwait(Duration.ofMillis(1))
                .expectNext("INC-001 - ABIERTA")
                .thenCancel()
                .verify(TIEMPO_MAXIMO);

        sonda.get().assertWasSubscribed();
        sonda.get().assertWasCancelled();
        assertTrue(traza.get().lineas().stream().anyMatch(l -> l.contains("evento=CANCELACION")),
                "doOnCancel debe registrar CANCELACION");
        assertTrue(traza.get().lineas().stream().noneMatch(l -> l.contains("evento=INICIO_CONSULTA") && l.contains("id=INC-002")),
                "No debe iniciarse la consulta de INC-002");
    }

    @Test
    void recuperacionReemplazaInc002YCompleta() {
        AtomicReference<Traza> traza = new AtomicReference<>();

        StepVerifier.withVirtualTime(() -> {
                    Traza t = new Traza("RECUPERACION", Schedulers.parallel());
                    traza.set(t);
                    return new FlujoResumenes(new ServicioIncidencias(ModoSimulacion.FALLO_INC_002, t), t)
                            .resumenesConRecuperacion();
                })
                .expectSubscription()
                .expectNoEvent(CASI_DEMORA).thenAwait(Duration.ofMillis(1))
                .expectNext("INC-001 - ABIERTA")
                .expectNoEvent(CASI_DEMORA).thenAwait(Duration.ofMillis(1))
                .expectNext("INC-002 - NO_DISPONIBLE")
                .expectNoEvent(CASI_DEMORA).thenAwait(Duration.ofMillis(1))
                .expectNext("INC-003 - CERRADA")
                .expectComplete()
                .verify(TIEMPO_MAXIMO);

        assertTrue(traza.get().lineas().stream().anyMatch(l -> l.contains("evento=RECUPERACION")), "Debe registrar la recuperación de INC-002");
        assertTrue(traza.get().lineas().stream().noneMatch(l -> l.contains("evento=ERROR")), "El error no debe llegar al flujo principal");
    }
}
