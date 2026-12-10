package co.com.bancoandino.transferencias.usecase.consulta;

import co.com.bancoandino.transferencias.model.commons.BusinessException;
import co.com.bancoandino.transferencias.model.commons.CodigoError;
import co.com.bancoandino.transferencias.model.transferencia.Transferencia;
import co.com.bancoandino.transferencias.model.transferencia.gateways.TransferenciaRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class ConsultarTransferenciaUseCase {

    private final TransferenciaRepository transferenciaRepository;

    public Mono<Transferencia> consultar(String id) {
        return transferenciaRepository.buscarPorId(id)
                .switchIfEmpty(Mono.error(new BusinessException(CodigoError.TRANSFERENCIA_NO_ENCONTRADA)));
    }
}
