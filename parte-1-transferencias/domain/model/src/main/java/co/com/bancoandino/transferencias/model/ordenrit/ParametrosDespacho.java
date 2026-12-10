package co.com.bancoandino.transferencias.model.ordenrit;

import java.time.Duration;

/**
 * @param maxEnVueloPorCuenta  ordenes simultaneas por cuenta (aislamiento de la cuenta pagadora)
 * @param lease                tiempo que una orden queda reclamada; debe superar el peor caso de reintentos
 * @param backoffBase          espera inicial entre reenvios
 * @param backoffMaximo        espera maxima entre reenvios
 * @param limiteReenvio        a partir de aqui no se reenvia: se verifica con GET (menor que 72 h)
 * @param ventanaVisibilidad   tiempo que tarda una orden en aparecer en el GET de la RIT (60 s)
 */
public record ParametrosDespacho(
        int maxEnVueloPorCuenta,
        Duration lease,
        Duration backoffBase,
        Duration backoffMaximo,
        Duration limiteReenvio,
        Duration ventanaVisibilidad) {

    private static final int MAX_EXPONENTE = 16;

    /** Espera exponencial acotada para el siguiente reenvio. */
    public Duration esperaParaIntento(int intento) {
        int exponente = Math.clamp(intento - 1L, 0, MAX_EXPONENTE);
        Duration espera = backoffBase.multipliedBy(1L << exponente);
        return espera.compareTo(backoffMaximo) > 0 ? backoffMaximo : espera;
    }
}
