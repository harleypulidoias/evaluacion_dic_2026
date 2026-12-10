package co.com.bancoandino.transferencias.model.rit;

import co.com.bancoandino.transferencias.model.commons.Enmascarador;
import co.com.bancoandino.transferencias.model.transferencia.TipoCuentaDestino;

public record OrdenEnvioRit(
        String referenciaOrigen,
        String bancoDestino,
        TipoCuentaDestino tipoCuenta,
        String cuentaDestino,
        String documentoBeneficiario,
        long valor) {

    @Override
    public String toString() {
        return "OrdenEnvioRit[referenciaOrigen=" + referenciaOrigen + ", bancoDestino=" + bancoDestino
                + ", cuentaDestino=" + Enmascarador.enmascarar(cuentaDestino)
                + ", documentoBeneficiario=" + Enmascarador.enmascarar(documentoBeneficiario)
                + ", valor=" + valor + "]";
    }
}
