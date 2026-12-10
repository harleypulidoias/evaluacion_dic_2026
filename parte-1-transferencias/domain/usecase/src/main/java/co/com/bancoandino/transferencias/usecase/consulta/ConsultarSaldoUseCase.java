package co.com.bancoandino.transferencias.usecase.consulta;

import co.com.bancoandino.transferencias.model.commons.BusinessException;
import co.com.bancoandino.transferencias.model.commons.CodigoError;
import co.com.bancoandino.transferencias.model.cuenta.Cuenta;
import co.com.bancoandino.transferencias.model.cuenta.gateways.CuentaRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class ConsultarSaldoUseCase {

    private final CuentaRepository cuentaRepository;

    public Mono<Cuenta> consultar(String numero) {
        return cuentaRepository.buscarPorNumero(numero)
                .switchIfEmpty(Mono.error(new BusinessException(CodigoError.CUENTA_NO_ENCONTRADA)));
    }
}
