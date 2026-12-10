package co.com.bancoandino.transferencias.model.transferencia;

import co.com.bancoandino.transferencias.model.commons.Enmascarador;
import lombok.Builder;

import java.time.OffsetDateTime;

@Builder(toBuilder = true)
public record Transferencia(
        String id,
        long cuentaOrigenId,
        String cuentaOrigen,
        String bancoDestino,
        TipoCuentaDestino tipoCuentaDestino,
        String cuentaDestino,
        String documentoBeneficiario,
        long valor,
        long gmf,
        EstadoTransferencia estado,
        String motivo,
        String referenciaRit,
        OffsetDateTime fechaCreacion,
        OffsetDateTime fechaActualizacion) {

    /** Evita que un log accidental del objeto exponga datos del beneficiario. */
    @Override
    public String toString() {
        return "Transferencia[id=" + id
                + ", cuentaOrigen=" + cuentaOrigen
                + ", bancoDestino=" + bancoDestino
                + ", cuentaDestino=" + Enmascarador.enmascarar(cuentaDestino)
                + ", documentoBeneficiario=" + Enmascarador.enmascarar(documentoBeneficiario)
                + ", valor=" + valor
                + ", gmf=" + gmf
                + ", estado=" + estado
                + ", motivo=" + motivo + "]";
    }
}
