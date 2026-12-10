package co.com.bancoandino.transferencias.model.transact;

/**
 * Falla de la que se tiene certeza (p. ej. RECHAZADA o 404 concluyente): habilita compensar.
 */
public class FallaDefinitivaException extends RuntimeException {

    public FallaDefinitivaException(String motivo) {
        super(motivo, null, false, false);
    }
}
