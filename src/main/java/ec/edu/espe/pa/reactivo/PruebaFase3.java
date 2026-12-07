package ec.edu.espe.pa.reactivo;

import ec.edu.espe.pa.reactivo.modelo.EstadoIncidencia;
import ec.edu.espe.pa.reactivo.modelo.Incidencia;
import ec.edu.espe.pa.reactivo.traza.Traza;
import reactor.core.scheduler.Schedulers;

public class PruebaFase3 {
    public static void main(String[] args) {
        System.out.println(new Incidencia("INC-002", EstadoIncidencia.EN_PROCESO).resumen());

        try {
            new Incidencia(null, EstadoIncidencia.ABIERTA);
        } catch (NullPointerException e) {
            System.out.println("No se pudo construir: " + e.getMessage());
        }

        try {
            new Incidencia("INC-001", null);
        } catch (NullPointerException e) {
            System.out.println("No se pudo construir: " + e.getMessage());
        }

        Traza traza = new Traza("PRUEBA", Schedulers.parallel());
        traza.registrar("SUSCRIPCION", null);
        traza.registrar("DATO_EMITIDO", "INC-001", "INC-001 - ABIERTA");
    }
}
