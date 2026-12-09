package ec.edu.espe.pa.reactivo;

import reactor.core.publisher.Flux;

public class PruebaTake {
    public static void main(String[] args) {
        System.out.println("=== a) doOnCancel ANTES de take(1) ===");
        Flux.just("A", "B", "C")
                .doOnCancel(() -> System.out.println("cancelación observada"))
                .take(1)
                .subscribe(System.out::println);

        System.out.println("=== b) doOnCancel DESPUÉS de take(1) ===");
        Flux.just("A", "B", "C")
                .take(1)
                .doOnCancel(() -> System.out.println("nunca se imprime"))
                .subscribe(System.out::println);

        System.out.println("=== c) variante a) con take(3) ===");
        Flux.just("A", "B", "C")
                .doOnCancel(() -> System.out.println("cancelación observada"))
                .take(3)
                .subscribe(System.out::println);
    }
}
