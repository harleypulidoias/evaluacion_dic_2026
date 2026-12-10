package co.com.bancoandino.transferencias.model.transact;

/** Todas las compensaciones terminaron; la operacion quedo revertida. */
public class TransaccionRevertidaException extends RuntimeException {

    private final String pasoFallido;

    public TransaccionRevertidaException(String pasoFallido, FallaDefinitivaException causa) {
        super("Revertida por falla en el paso " + pasoFallido + ": " + causa.getMessage(), causa, false, false);
        this.pasoFallido = pasoFallido;
    }

    public String getPasoFallido() {
        return pasoFallido;
    }

    public String getMotivo() {
        return getCause().getMessage();
    }
}
