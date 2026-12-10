package co.com.bancoandino.transferencias.usecase.despacho;

import co.com.bancoandino.transferencias.model.rit.ResultadoRit;
import co.com.bancoandino.transferencias.model.transact.FallaDefinitivaException;

/** La RIT respondio 200 con RECHAZADA: es concluyente y habilita el reverso. */
public class RechazoRitException extends FallaDefinitivaException {

    private final transient ResultadoRit resultado;

    public RechazoRitException(ResultadoRit resultado) {
        super(resultado.motivo() == null || resultado.motivo().isBlank() ? "RECHAZADA_POR_RIT" : resultado.motivo());
        this.resultado = resultado;
    }

    public ResultadoRit getResultado() {
        return resultado;
    }
}
