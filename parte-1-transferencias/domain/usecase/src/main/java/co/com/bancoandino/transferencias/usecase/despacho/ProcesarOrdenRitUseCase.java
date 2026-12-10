package co.com.bancoandino.transferencias.usecase.despacho;

import co.com.bancoandino.transferencias.model.commons.gateways.UnidadDeTrabajo;
import co.com.bancoandino.transferencias.model.cuenta.gateways.CuentaRepository;
import co.com.bancoandino.transferencias.model.movimiento.Movimiento;
import co.com.bancoandino.transferencias.model.movimiento.TipoMovimiento;
import co.com.bancoandino.transferencias.model.movimiento.gateways.MovimientoRepository;
import co.com.bancoandino.transferencias.model.ordenrit.OrdenRit;
import co.com.bancoandino.transferencias.model.ordenrit.ParametrosDespacho;
import co.com.bancoandino.transferencias.model.ordenrit.gateways.OrdenRitRepository;
import co.com.bancoandino.transferencias.model.rit.OrdenEnvioRit;
import co.com.bancoandino.transferencias.model.rit.ResultadoRit;
import co.com.bancoandino.transferencias.model.rit.RitNoDisponibleException;
import co.com.bancoandino.transferencias.model.rit.gateways.RitGateway;
import co.com.bancoandino.transferencias.model.transact.FallaDefinitivaException;
import co.com.bancoandino.transferencias.model.transact.Transact;
import co.com.bancoandino.transferencias.model.transact.TransaccionRevertidaException;
import co.com.bancoandino.transferencias.model.transferencia.EstadoTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.ParametrosTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.Transferencia;
import co.com.bancoandino.transferencias.model.transferencia.gateways.TransferenciaRepository;
import co.com.bancoandino.transferencias.usecase.despacho.ResultadoProcesamiento.Accion;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Envia a la RIT las ordenes de la bandeja de salida y aplica su resultado.
 *
 * <ul>
 *   <li>ACEPTADA: la transferencia queda EXITOSA.</li>
 *   <li>RECHAZADA o 404 concluyente: Transact compensa el debito (reverso completo).</li>
 *   <li>Resultado incierto (timeout, 503, corte): se reenvia con la misma referencia_origen;
 *       nunca se reversa, porque la RIT pudo haber registrado la orden.</li>
 *   <li>Tras el limite de reenvio: se consulta con GET pasada la ventana de visibilidad.</li>
 * </ul>
 */
@RequiredArgsConstructor
public class ProcesarOrdenRitUseCase {

    static final String NO_REGISTRADA_EN_RIT = "NO_REGISTRADA_EN_RIT";

    private final TransferenciaRepository transferenciaRepository;
    private final OrdenRitRepository ordenRitRepository;
    private final MovimientoRepository movimientoRepository;
    private final CuentaRepository cuentaRepository;
    private final RitGateway ritGateway;
    private final UnidadDeTrabajo unidadDeTrabajo;
    private final ParametrosDespacho parametrosDespacho;
    private final ParametrosTransferencia parametrosTransferencia;
    private final Clock clock;

    public Flux<OrdenRit> reclamar(int cupos) {
        if (cupos <= 0) {
            return Flux.empty();
        }
        OffsetDateTime ahora = ahora();
        return ordenRitRepository.reclamar(cupos, parametrosDespacho.maxEnVueloPorCuenta(), ahora,
                ahora.plus(parametrosDespacho.lease()));
    }

    public Mono<ResultadoProcesamiento> procesar(OrdenRit orden) {
        return transferenciaRepository.buscarPorId(orden.transferenciaId())
                .flatMap(transferencia -> {
                    if (transferencia.estado() != EstadoTransferencia.EN_PROCESO) {
                        return ordenRitRepository.completar(orden.transferenciaId())
                                .thenReturn(resultado(orden, Accion.YA_FINALIZADA, transferencia.estado().name()));
                    }
                    OffsetDateTime ahora = ahora();
                    return enFaseDeVerificacion(orden, ahora)
                            ? verificar(orden, transferencia, ahora)
                            : enviar(orden, transferencia, ahora);
                })
                .switchIfEmpty(Mono.defer(() -> ordenRitRepository.marcarRevisionManual(orden.transferenciaId())
                        .thenReturn(resultado(orden, Accion.REVISION_MANUAL, "Orden sin transferencia"))));
    }

    private boolean enFaseDeVerificacion(OrdenRit orden, OffsetDateTime ahora) {
        return !ahora.isBefore(orden.fechaCreacion().plus(parametrosDespacho.limiteReenvio()));
    }

    private Mono<ResultadoProcesamiento> enviar(OrdenRit orden, Transferencia transferencia, OffsetDateTime ahora) {
        Mono<ResultadoProcesamiento> saga = Transact.con(new Contexto(transferencia, null))
                .pasoEjecutado("debito", this::reversar)
                .paso("envio-rit", ctx -> ritGateway.enviarOrden(ordenEnvio(transferencia)).flatMap(ctx::conResultado))
                .ejecutar()
                .flatMap(ctx -> confirmar(ctx, orden));

        return ordenRitRepository.registrarEnvio(orden.transferenciaId(), ahora)
                .then(saga)
                .onErrorResume(TransaccionRevertidaException.class,
                        e -> Mono.just(resultado(orden, Accion.RECHAZADA_REVERSADA, e.getMotivo())))
                .onErrorResume(RitNoDisponibleException.class, e -> {
                    OffsetDateTime proximo = ahora.plus(parametrosDespacho.esperaParaIntento(orden.intentos() + 1));
                    return ordenRitRepository.reprogramar(orden.transferenciaId(), proximo)
                            .thenReturn(resultado(orden, Accion.REPROGRAMADA, e.getMessage()));
                });
    }

    /**
     * Ya no se reenvia (limite de reenvio). Pasada la ventana de visibilidad desde el ultimo POST,
     * el GET es concluyente: 200 aplica el estado; 404 significa que la RIT nunca la registro.
     */
    private Mono<ResultadoProcesamiento> verificar(OrdenRit orden, Transferencia transferencia, OffsetDateTime ahora) {
        if (orden.ultimoPost() != null) {
            OffsetDateTime visibleDesde = orden.ultimoPost().plus(parametrosDespacho.ventanaVisibilidad());
            if (ahora.isBefore(visibleDesde)) {
                return ordenRitRepository.reprogramar(orden.transferenciaId(), visibleDesde)
                        .thenReturn(resultado(orden, Accion.REPROGRAMADA, "Esperando ventana de visibilidad"));
            }
        }
        return Transact.con(new Contexto(transferencia, null))
                .pasoEjecutado("debito", this::reversar)
                .paso("verificacion-rit", ctx -> ritGateway.consultarOrden(transferencia.id())
                        .switchIfEmpty(Mono.error(new FallaDefinitivaException(NO_REGISTRADA_EN_RIT)))
                        .flatMap(ctx::conResultado))
                .ejecutar()
                .flatMap(ctx -> confirmar(ctx, orden))
                .onErrorResume(TransaccionRevertidaException.class,
                        e -> Mono.just(resultado(orden, Accion.RECHAZADA_REVERSADA, e.getMotivo())))
                .onErrorResume(RitNoDisponibleException.class,
                        e -> ordenRitRepository.marcarRevisionManual(orden.transferenciaId())
                                .thenReturn(resultado(orden, Accion.REVISION_MANUAL, e.getMessage())));
    }

    private Mono<ResultadoProcesamiento> confirmar(Contexto ctx, OrdenRit orden) {
        ResultadoRit rit = ctx.resultado();
        Mono<Void> transaccion = transferenciaRepository
                .finalizar(orden.transferenciaId(), EstadoTransferencia.EXITOSA, rit.motivo(), rit.referenciaRit(), ahora())
                .then(ordenRitRepository.completar(orden.transferenciaId()));
        return unidadDeTrabajo.enTransaccion(transaccion)
                .thenReturn(resultado(orden, Accion.EXITOSA, rit.referenciaRit()));
    }

    /**
     * Compensacion del debito, idempotente: solo reversa si logra pasar la transferencia de
     * EN_PROCESO a RECHAZADA, y los movimientos de reverso son unicos por referencia y tipo.
     */
    private Mono<Void> reversar(Contexto ctx, FallaDefinitivaException causa) {
        Transferencia t = ctx.transferencia();
        String referenciaRit = causa instanceof RechazoRitException rechazo ? rechazo.getResultado().referenciaRit() : null;
        OffsetDateTime ahora = ahora();
        Mono<Void> transaccion = transferenciaRepository
                .finalizar(t.id(), EstadoTransferencia.RECHAZADA, causa.getMessage(), referenciaRit, ahora)
                .flatMap(finalizada -> Boolean.TRUE.equals(finalizada) ? devolverDinero(t, ahora) : Mono.empty())
                .then(ordenRitRepository.completar(t.id()));
        return unidadDeTrabajo.enTransaccion(transaccion);
    }

    private Mono<Void> devolverDinero(Transferencia t, OffsetDateTime ahora) {
        Mono<Boolean> reversoValor = movimientoRepository.registrar(
                movimiento(t, TipoMovimiento.REVERSO_TRANSFERENCIA, t.valor(), ahora));
        Mono<Boolean> reversoGmf = t.gmf() > 0
                ? movimientoRepository.registrar(movimiento(t, TipoMovimiento.REVERSO_GMF, t.gmf(), ahora))
                : Mono.just(true);
        return reversoValor.flatMap(insertado -> Boolean.TRUE.equals(insertado)
                ? reversoGmf.then(cuentaRepository.acreditarReverso(t.cuentaOrigenId(), t.valor(), t.gmf(),
                        t.fechaCreacion().atZoneSameInstant(parametrosTransferencia.zona()).toLocalDate()))
                : Mono.empty());
    }

    private static Movimiento movimiento(Transferencia t, TipoMovimiento tipo, long valor, OffsetDateTime ahora) {
        return Movimiento.builder()
                .cuentaId(t.cuentaOrigenId())
                .fechaHora(ahora)
                .tipo(tipo)
                .valor(valor)
                .referencia(t.id())
                .transferenciaId(t.id())
                .build();
    }

    private static OrdenEnvioRit ordenEnvio(Transferencia t) {
        return new OrdenEnvioRit(t.id(), t.bancoDestino(), t.tipoCuentaDestino(), t.cuentaDestino(),
                t.documentoBeneficiario(), t.valor());
    }

    private static ResultadoProcesamiento resultado(OrdenRit orden, Accion accion, String detalle) {
        return new ResultadoProcesamiento(orden.transferenciaId(), accion, detalle);
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.now(clock.withZone(parametrosTransferencia.zona()));
    }

    private record Contexto(Transferencia transferencia, ResultadoRit resultado) {

        /** ACEPTADA continua la saga; RECHAZADA es una falla definitiva que dispara el reverso. */
        Mono<Contexto> conResultado(ResultadoRit rit) {
            return rit.aceptada()
                    ? Mono.just(new Contexto(transferencia, rit))
                    : Mono.error(new RechazoRitException(rit));
        }
    }
}
