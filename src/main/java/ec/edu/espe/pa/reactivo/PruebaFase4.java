package ec.edu.espe.pa.reactivo;

import ec.edu.espe.pa.reactivo.modelo.Incidencia;
import ec.edu.espe.pa.reactivo.servicio.ModoSimulacion;
import ec.edu.espe.pa.reactivo.servicio.ServicioIncidencias;
import ec.edu.espe.pa.reactivo.traza.Traza;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class PruebaFase4 {

    public static void main(String[] args) throws InterruptedException {
        probar(ModoSimulacion.NORMAL, "INC-001", "NORMAL");
        probar(ModoSimulacion.FALLO_INC_002, "INC-002", "FALLO");
    }

    static void probar(ModoSimulacion modo, String id, String escenario) throws InterruptedException {
        Traza traza = new Traza(escenario, Schedulers.parallel());
        ServicioIncidencias servicio = new ServicioIncidencias(modo, traza);
        Mono<Incidencia> consulta = servicio.consultar(id);   // sin suscribirse
        System.out.println("[" + escenario + "] líneas de traza sin suscribirse: " + traza.lineas().size());

        CountDownLatch fin = new CountDownLatch(1);
        consulta.doFinally(s -> fin.countDown()).subscribe(
                inc -> traza.registrar("RECIBIDO", inc.id(), inc.resumen()),
                e -> traza.registrar("ERROR", id, e.getClass().getSimpleName() + ": " + e.getMessage()));
        traza.registrar("MAIN_LIBRE", null);

        fin.await(2, TimeUnit.SECONDS);
    }
}
