package co.com.bancoandino.transferencias.model.ordenrit;

import lombok.Builder;

import java.time.OffsetDateTime;

/**
 * Bandeja de salida (outbox) hacia la RIT. Se crea en la misma transaccion del debito, asi
 * ningun debito queda sin su orden aunque el servicio se reinicie.
 */
@Builder(toBuilder = true)
public record OrdenRit(
        String transferenciaId,
        long cuentaId,
        EstadoOrdenRit estado,
        int intentos,
        OffsetDateTime proximoIntento,
        OffsetDateTime leaseHasta,
        OffsetDateTime ultimoPost,
        OffsetDateTime fechaCreacion) {
}
