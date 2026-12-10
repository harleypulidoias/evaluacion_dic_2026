package co.com.bancoandino.transferencias.model.idempotencia.gateways;

import co.com.bancoandino.transferencias.model.commons.CodigoError;
import co.com.bancoandino.transferencias.model.idempotencia.RegistroIdempotencia;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;

public interface IdempotenciaRepository {

    Mono<RegistroIdempotencia> buscar(String llave);

    /**
     * Inserta el registro (elimina antes uno vencido con la misma llave). Devuelve false si
     * otra solicitud ya reservo la llave.
     */
    Mono<Boolean> reservar(RegistroIdempotencia registro);

    /** Guarda el resultado en la misma transaccion de la reserva. */
    Mono<Void> completar(String llave, String transferenciaId, CodigoError codigoError);

    Mono<Long> eliminarVencidos(OffsetDateTime ahora);
}
