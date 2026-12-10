package co.com.bancoandino.transferencias.model.commons.gateways;

import reactor.core.publisher.Mono;

/**
 * Ejecuta un flujo dentro de una transaccion local corta de base de datos.
 * Nunca se debe invocar la RIT dentro de este flujo (causa raiz del incidente).
 */
public interface UnidadDeTrabajo {
    <T> Mono<T> enTransaccion(Mono<T> flujo);
}
