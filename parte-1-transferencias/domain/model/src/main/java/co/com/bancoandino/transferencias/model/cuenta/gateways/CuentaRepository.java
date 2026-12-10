package co.com.bancoandino.transferencias.model.cuenta.gateways;

import co.com.bancoandino.transferencias.model.cuenta.Cuenta;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

public interface CuentaRepository {

    Mono<Cuenta> buscarPorNumero(String numero);

    /**
     * Debito atomico y condicional: solo afecta la fila si la cuenta sigue ACTIVA, cubre
     * valor + GMF y no supera el limite diario. Devuelve false si no se pudo debitar.
     */
    Mono<Boolean> debitar(long cuentaId, long valor, long gmf, LocalDate hoy, long limiteDiario);

    /** Devuelve valor + GMF y libera el cupo diario consumido el dia de la transferencia. */
    Mono<Void> acreditarReverso(long cuentaId, long valor, long gmf, LocalDate diaTransferencia);
}
