package co.com.bancoandino.transferencias.model.ordenrit.gateways;

import co.com.bancoandino.transferencias.model.ordenrit.OrdenRit;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;

public interface OrdenRitRepository {

    Mono<Void> crear(OrdenRit orden);

    /**
     * Reclama hasta {@code limite} ordenes vencidas repartiendo de forma justa por cuenta: ninguna
     * cuenta puede tener mas de {@code maxPorCuenta} ordenes en vuelo. Incluye leases vencidos
     * (recuperacion tras reinicio).
     */
    Flux<OrdenRit> reclamar(int limite, int maxPorCuenta, OffsetDateTime ahora, OffsetDateTime leaseHasta);

    Mono<Void> registrarEnvio(String transferenciaId, OffsetDateTime ahora);

    Mono<Void> reprogramar(String transferenciaId, OffsetDateTime proximoIntento);

    Mono<Void> completar(String transferenciaId);

    Mono<Void> marcarRevisionManual(String transferenciaId);
}
