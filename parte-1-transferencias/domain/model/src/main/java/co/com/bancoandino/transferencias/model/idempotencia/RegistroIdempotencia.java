package co.com.bancoandino.transferencias.model.idempotencia;

import co.com.bancoandino.transferencias.model.commons.CodigoError;
import lombok.Builder;

import java.time.OffsetDateTime;

/**
 * Resultado guardado para una Idempotency-Key: la transferencia creada o el error de negocio.
 */
@Builder(toBuilder = true)
public record RegistroIdempotencia(
        String llave,
        String huella,
        String transferenciaId,
        CodigoError codigoError,
        OffsetDateTime fechaCreacion,
        OffsetDateTime expiraEn) {

    public boolean vigente(OffsetDateTime ahora) {
        return expiraEn.isAfter(ahora);
    }

    public boolean completo() {
        return transferenciaId != null || codigoError != null;
    }
}
