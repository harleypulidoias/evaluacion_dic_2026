package co.com.bancoandino.transferencias.model.movimiento;

import lombok.Builder;

import java.time.OffsetDateTime;

@Builder
public record Movimiento(
        Long id,
        long cuentaId,
        OffsetDateTime fechaHora,
        TipoMovimiento tipo,
        long valor,
        String referencia,
        String transferenciaId) {
}
