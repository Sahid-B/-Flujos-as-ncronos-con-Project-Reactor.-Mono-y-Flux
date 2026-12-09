package ec.edu.espe.pa.reactivo;

import ec.edu.espe.pa.reactivo.flujo.FlujoResumenes;
import ec.edu.espe.pa.reactivo.servicio.ModoSimulacion;
import ec.edu.espe.pa.reactivo.servicio.ServicioIncidencias;
import ec.edu.espe.pa.reactivo.traza.Traza;
import reactor.core.scheduler.Schedulers;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class PruebaFase5 {

    public static void main(String[] args) throws InterruptedException {
        Traza traza = new Traza("NORMAL", Schedulers.parallel());
        FlujoResumenes flujo = new FlujoResumenes(
                new ServicioIncidencias(ModoSimulacion.NORMAL, traza), traza);

        CountDownLatch fin = new CountDownLatch(1);
        flujo.resumenes().doFinally(s -> fin.countDown()).subscribe(linea -> { }, e -> { });
        traza.registrar("MAIN_LIBRE", null);

        fin.await(5, TimeUnit.SECONDS);
    }
}
