package co.com.bancoandino.transferencias.usecase.transferencia;

import co.com.bancoandino.transferencias.model.idempotencia.gateways.IdempotenciaRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.OffsetDateTime;

@RequiredArgsConstructor
public class DepurarIdempotenciaUseCase {

    private final IdempotenciaRepository idempotenciaRepository;
    private final Clock clock;

    public Mono<Long> depurar() {
        return idempotenciaRepository.eliminarVencidos(OffsetDateTime.now(clock));
    }
}
