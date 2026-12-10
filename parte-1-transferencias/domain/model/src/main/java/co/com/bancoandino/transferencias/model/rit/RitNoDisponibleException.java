package co.com.bancoandino.transferencias.model.rit;

/**
 * Resultado incierto: 5xx, timeout, corte de conexion, circuito abierto o respuesta no
 * reconocida. La orden pudo quedar registrada en la RIT, por eso nunca se reversa por esta causa.
 */
public class RitNoDisponibleException extends RuntimeException {

    public RitNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public RitNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
