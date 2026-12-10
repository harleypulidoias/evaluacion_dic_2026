package co.com.bancoandino.transferencias.model.rit.gateways;

import co.com.bancoandino.transferencias.model.rit.OrdenEnvioRit;
import co.com.bancoandino.transferencias.model.rit.ResultadoRit;
import reactor.core.publisher.Mono;

public interface RitGateway {

    /** POST idempotente por referencia_origen. Error {@code RitNoDisponibleException} si es incierto. */
    Mono<ResultadoRit> enviarOrden(OrdenEnvioRit orden);

    /** GET de la orden. Vacio si la RIT responde 404 (no la tiene registrada). */
    Mono<ResultadoRit> consultarOrden(String referenciaOrigen);
}
