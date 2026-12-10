package co.com.bancoandino.transferencias.model.transact;

/** Una compensacion fallo; se reintenta mas tarde (las compensaciones deben ser idempotentes). */
public class CompensacionFallidaException extends RuntimeException {

    public CompensacionFallidaException(String paso, Throwable causa) {
        super("Fallo la compensacion del paso " + paso, causa);
    }
}
