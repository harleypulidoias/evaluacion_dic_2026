package co.com.bancoandino.transferencias.model.movimiento.gateways;

import co.com.bancoandino.transferencias.model.movimiento.Movimiento;
import reactor.core.publisher.Mono;

public interface MovimientoRepository {

    /** Registra el movimiento. Devuelve false si ya existia uno con la misma referencia y tipo. */
    Mono<Boolean> registrar(Movimiento movimiento);
}
