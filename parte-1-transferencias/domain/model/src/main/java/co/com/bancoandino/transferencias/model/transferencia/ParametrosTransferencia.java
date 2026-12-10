package co.com.bancoandino.transferencias.model.transferencia;

import java.time.Duration;
import java.time.ZoneId;

/**
 * @param limiteDiarioNatural  tope diario para cuentas de persona natural (10.000.000)
 * @param retencionIdempotencia cuanto tiempo se responde igual ante la misma Idempotency-Key
 * @param zona                 zona horaria que define el dia calendario del limite
 */
public record ParametrosTransferencia(long limiteDiarioNatural, Duration retencionIdempotencia, ZoneId zona) {
}
