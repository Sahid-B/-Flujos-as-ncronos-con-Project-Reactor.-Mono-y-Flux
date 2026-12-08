package ec.edu.espe.pa.reactivo;

import ec.edu.espe.pa.reactivo.flujo.FlujoResumenes;
import ec.edu.espe.pa.reactivo.servicio.ModoSimulacion;
import ec.edu.espe.pa.reactivo.servicio.ServicioIncidencias;
import ec.edu.espe.pa.reactivo.traza.Traza;
import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;
import reactor.core.scheduler.Schedulers;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class App {

    public static void main(String[] args) throws InterruptedException {
        String escenario = args.length > 0 ? args[0].toUpperCase() : "TODOS";
        switch (escenario) {
            case "EXITO" -> ejecutar("EXITO", ModoSimulacion.NORMAL, false, false);
            case "ERROR" -> ejecutar("ERROR", ModoSimulacion.FALLO_INC_002, false, false);
            case "CANCELACION" -> ejecutar("CANCELACION", ModoSimulacion.NORMAL, true, false);
            case "RECUPERACION" -> ejecutar("RECUPERACION", ModoSimulacion.FALLO_INC_002, false, true);
            default -> System.out.println("Use EXITO, ERROR, CANCELACION o RECUPERACION");
        }
    }

    static void ejecutar(String escenario, ModoSimulacion modo, boolean cancelarTrasPrimera, boolean recuperar)
            throws InterruptedException {
        Traza traza = new Traza(escenario, Schedulers.parallel());
        FlujoResumenes flujo = new FlujoResumenes(new ServicioIncidencias(modo, traza), traza);
        CountDownLatch fin = new CountDownLatch(1);

        Flux<String> fuente = recuperar ? flujo.resumenesConRecuperacion() : flujo.resumenes();
        fuente.subscribe(new BaseSubscriber<String>() {
            @Override
            protected void hookOnNext(String linea) {
                traza.registrar("CONSUMIDOR_RECIBE", linea.substring(0, 7), linea);
                if (cancelarTrasPrimera) {
                    cancel();
                }
            }

            @Override
            protected void hookOnComplete() {
                traza.registrar("CONSUMIDOR_COMPLETA", null);
            }

            @Override
            protected void hookOnError(Throwable e) {
                traza.registrar("CONSUMIDOR_ERROR", null, e.getMessage());
            }

            @Override
            protected void hookOnCancel() {
                traza.registrar("CONSUMIDOR_CANCELA", null);
            }

            @Override
            protected void hookFinally(SignalType tipo) {
                fin.countDown();
            }
        });
        traza.registrar("MAIN_LIBRE", null);

        if (!fin.await(5, TimeUnit.SECONDS)) {
            traza.registrar("TIEMPO_MAXIMO", null);
        }
        if (cancelarTrasPrimera) {
            TimeUnit.MILLISECONDS.sleep(600);   // ventana de observación en main, fuera de la canalización
            traza.registrar("FIN_OBSERVACION", null);
        }
    }
}
