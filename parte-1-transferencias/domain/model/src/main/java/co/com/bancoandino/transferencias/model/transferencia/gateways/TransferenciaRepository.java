package co.com.bancoandino.transferencias.model.transferencia.gateways;

import co.com.bancoandino.transferencias.model.transferencia.EstadoTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.Transferencia;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;

public interface TransferenciaRepository {

    Mono<String> siguienteId();

    Mono<Transferencia> guardar(Transferencia transferencia);

    Mono<Transferencia> buscarPorId(String id);

    /**
     * Cambia el estado solo si la transferencia sigue EN_PROCESO. Devuelve false si otro
     * proceso ya la finalizo (protege contra reversos o confirmaciones dobles).
     */
    Mono<Boolean> finalizar(String id, EstadoTransferencia estado, String motivo, String referenciaRit,
                            OffsetDateTime ahora);
}
