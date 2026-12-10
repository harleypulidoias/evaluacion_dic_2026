package co.com.bancoandino.transferencias.model.transact;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Patron Transact (saga): ejecuta pasos en orden y, si uno falla de forma definitiva, ejecuta
 * las compensaciones de los pasos ya completados en orden inverso.
 *
 * <p>Solo {@link FallaDefinitivaException} dispara compensaciones. Cualquier otro error se
 * propaga intacto: ante un resultado incierto no se revierte nada, porque el efecto externo pudo
 * haber ocurrido (por ejemplo, la RIT registro la orden pero se corto la conexion).</p>
 *
 * @param <C> contexto que fluye entre los pasos
 */
public final class Transact<C> {

    private final C contexto;
    private final List<Paso<C>> pasos = new ArrayList<>();

    private Transact(C contexto) {
        this.contexto = Objects.requireNonNull(contexto);
    }

    public static <C> Transact<C> con(C contexto) {
        return new Transact<>(contexto);
    }

    /** Paso cuyo efecto ya ocurrio en un proceso anterior (p. ej. el debito ya confirmado). */
    public Transact<C> pasoEjecutado(String nombre, BiFunction<C, FallaDefinitivaException, Mono<Void>> compensacion) {
        return paso(nombre, Mono::just, compensacion);
    }

    /** Paso sin efecto que revertir. */
    public Transact<C> paso(String nombre, Function<C, Mono<C>> accion) {
        return paso(nombre, accion, (ctx, causa) -> Mono.empty());
    }

    public Transact<C> paso(String nombre, Function<C, Mono<C>> accion, BiFunction<C, FallaDefinitivaException, Mono<Void>> compensacion) {
        pasos.add(new Paso<>(nombre, accion, compensacion));
        return this;
    }

    public Mono<C> ejecutar() {
        return Mono.defer(() -> ejecutarDesde(0, contexto, new ArrayDeque<>()));
    }

    private Mono<C> ejecutarDesde(int indice, C ctx, Deque<Paso<C>> completados) {
        if (indice == pasos.size()) {
            return Mono.just(ctx);
        }
        Paso<C> paso = pasos.get(indice);
        return Mono.defer(() -> paso.accion().apply(ctx))
                .defaultIfEmpty(ctx)
                .onErrorResume(FallaDefinitivaException.class, e -> compensar(ctx, completados, paso.nombre(), e))
                .flatMap(siguiente -> {
                    completados.push(paso);
                    return ejecutarDesde(indice + 1, siguiente, completados);
                });
    }

    private Mono<C> compensar(C ctx, Deque<Paso<C>> completados, String pasoFallido, FallaDefinitivaException causa) {
        List<Paso<C>> aCompensar = new ArrayList<>(completados);
        return Flux.fromIterable(aCompensar)
                .concatMap(p -> Mono.defer(() -> p.compensacion().apply(ctx, causa))
                        .onErrorMap(e -> new CompensacionFallidaException(p.nombre(), e)))
                .then(Mono.error(new TransaccionRevertidaException(pasoFallido, causa)));
    }

    private record Paso<C>(String nombre, Function<C, Mono<C>> accion, BiFunction<C, FallaDefinitivaException, Mono<Void>> compensacion) {
    }
}
