package co.com.bancoandino.transferencias.model.ordenrit;

public enum EstadoOrdenRit {
    /** Lista para enviar o verificar cuando llegue proximo_intento. */
    PENDIENTE,
    /** Reclamada por un despachador hasta lease_hasta; si vence, se vuelve a reclamar. */
    EN_VUELO,
    /** La transferencia ya tiene estado final. */
    COMPLETADA,
    /** No se pudo determinar el resultado en la RIT; requiere operacion humana. */
    REVISION_MANUAL
}
