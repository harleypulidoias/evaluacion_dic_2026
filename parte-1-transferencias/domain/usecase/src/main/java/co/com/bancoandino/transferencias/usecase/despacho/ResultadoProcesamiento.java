package co.com.bancoandino.transferencias.usecase.despacho;

/** Lo que paso con una orden; la capa de entrada lo registra en logs con el id de la transferencia. */
public record ResultadoProcesamiento(String transferenciaId, Accion accion, String detalle) {

    public enum Accion {
        EXITOSA,
        RECHAZADA_REVERSADA,
        REPROGRAMADA,
        REVISION_MANUAL,
        YA_FINALIZADA
    }
}
