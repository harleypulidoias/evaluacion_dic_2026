package co.com.bancoandino.transferencias.usecase.transferencia;

import co.com.bancoandino.transferencias.model.commons.BusinessException;
import co.com.bancoandino.transferencias.model.commons.CodigoError;
import co.com.bancoandino.transferencias.model.commons.gateways.UnidadDeTrabajo;
import co.com.bancoandino.transferencias.model.cuenta.Cuenta;
import co.com.bancoandino.transferencias.model.cuenta.ReglasDebito;
import co.com.bancoandino.transferencias.model.cuenta.gateways.CuentaRepository;
import co.com.bancoandino.transferencias.model.idempotencia.RegistroIdempotencia;
import co.com.bancoandino.transferencias.model.idempotencia.gateways.IdempotenciaRepository;
import co.com.bancoandino.transferencias.model.movimiento.Movimiento;
import co.com.bancoandino.transferencias.model.movimiento.TipoMovimiento;
import co.com.bancoandino.transferencias.model.movimiento.gateways.MovimientoRepository;
import co.com.bancoandino.transferencias.model.ordenrit.EstadoOrdenRit;
import co.com.bancoandino.transferencias.model.ordenrit.OrdenRit;
import co.com.bancoandino.transferencias.model.ordenrit.gateways.OrdenRitRepository;
import co.com.bancoandino.transferencias.model.transferencia.EstadoTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.ParametrosTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.SolicitudTransferencia;
import co.com.bancoandino.transferencias.model.transferencia.SolicitudTransferencia.SolicitudValida;
import co.com.bancoandino.transferencias.model.transferencia.Transferencia;
import co.com.bancoandino.transferencias.model.transferencia.gateways.TransferenciaRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Valida, debita y registra la transferencia en una transaccion local corta junto con su orden
 * para la RIT (outbox). No llama a la RIT: el envio es asincrono y lo hace el despachador.
 */
@RequiredArgsConstructor
public class CrearTransferenciaUseCase {

    private static final int REINTENTOS_LLAVE_CONCURRENTE = 3;

    private final CuentaRepository cuentaRepository;
    private final MovimientoRepository movimientoRepository;
    private final TransferenciaRepository transferenciaRepository;
    private final IdempotenciaRepository idempotenciaRepository;
    private final OrdenRitRepository ordenRitRepository;
    private final UnidadDeTrabajo unidadDeTrabajo;
    private final ParametrosTransferencia parametros;
    private final Clock clock;

    public Mono<Transferencia> crear(SolicitudTransferencia solicitud) {
        return Mono.fromCallable(solicitud::validar)
                .flatMap(valida -> buscarPrevia(valida)
                        .switchIfEmpty(Mono.defer(() -> procesarNueva(valida))));
    }

    private Mono<Transferencia> buscarPrevia(SolicitudValida solicitud) {
        OffsetDateTime ahora = ahora();
        return idempotenciaRepository.buscar(solicitud.idempotencyKey())
                .filter(registro -> registro.vigente(ahora))
                .flatMap(registro -> repetir(registro, solicitud));
    }

    private Mono<Transferencia> repetir(RegistroIdempotencia registro, SolicitudValida solicitud) {
        if (!registro.huella().equals(solicitud.huella())) {
            return Mono.error(new BusinessException(CodigoError.IDEMPOTENCIA_EN_CONFLICTO));
        }
        if (registro.codigoError() != null) {
            return Mono.error(new BusinessException(registro.codigoError()));
        }
        return transferenciaRepository.buscarPorId(registro.transferenciaId());
    }

    private Mono<Transferencia> procesarNueva(SolicitudValida solicitud) {
        OffsetDateTime ahora = ahora();
        RegistroIdempotencia reserva = RegistroIdempotencia.builder()
                .llave(solicitud.idempotencyKey())
                .huella(solicitud.huella())
                .fechaCreacion(ahora)
                .expiraEn(ahora.plus(parametros.retencionIdempotencia()))
                .build();

        Mono<Resultado> transaccion = idempotenciaRepository.reservar(reserva)
                .flatMap(reservada -> Boolean.TRUE.equals(reservada)
                        ? debitarYRegistrar(solicitud, ahora)
                        : Mono.just(Resultado.LLAVE_EN_USO));

        return unidadDeTrabajo.enTransaccion(transaccion)
                .flatMap(resultado -> {
                    if (resultado.error() != null) {
                        return Mono.error(new BusinessException(resultado.error()));
                    }
                    if (resultado.transferencia() != null) {
                        return Mono.just(resultado.transferencia());
                    }
                    return repetirConcurrente(solicitud);
                });
    }

    /** Otra solicitud con la misma llave gano la reserva: se responde con su resultado. */
    private Mono<Transferencia> repetirConcurrente(SolicitudValida solicitud) {
        return Mono.defer(() -> idempotenciaRepository.buscar(solicitud.idempotencyKey()))
                .switchIfEmpty(Mono.error(new IllegalStateException("Reserva de idempotencia aun no visible")))
                .retryWhen(Retry.backoff(REINTENTOS_LLAVE_CONCURRENTE, Duration.ofMillis(20))
                        .filter(IllegalStateException.class::isInstance))
                .flatMap(registro -> repetir(registro, solicitud));
    }

    private Mono<Resultado> debitarYRegistrar(SolicitudValida solicitud, OffsetDateTime ahora) {
        LocalDate hoy = ahora.atZoneSameInstant(parametros.zona()).toLocalDate();
        long limite = parametros.limiteDiarioNatural();
        return cuentaRepository.buscarPorNumero(solicitud.cuentaOrigen())
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(posibleCuenta -> {
                    Cuenta cuenta = posibleCuenta.orElse(null);
                    long gmf = cuenta == null ? 0L : ReglasDebito.calcularGmf(solicitud.valor(), cuenta.exentaGmf());
                    Optional<CodigoError> error = ReglasDebito.validar(cuenta, solicitud.valor(), gmf, hoy, limite);
                    if (error.isPresent()) {
                        return rechazar(solicitud, error.get());
                    }
                    return cuentaRepository.debitar(cuenta.id(), solicitud.valor(), gmf, hoy, limite)
                            .flatMap(debitada -> Boolean.TRUE.equals(debitada)
                                    ? registrar(solicitud, cuenta, gmf, ahora)
                                    : diagnosticar(solicitud, hoy, limite));
                });
    }

    /** El UPDATE condicional no afecto filas: otra transaccion cambio la cuenta entre la lectura y el debito. */
    private Mono<Resultado> diagnosticar(SolicitudValida solicitud, LocalDate hoy, long limite) {
        return cuentaRepository.buscarPorNumero(solicitud.cuentaOrigen())
                .map(cuenta -> ReglasDebito.validar(cuenta, solicitud.valor(),
                                ReglasDebito.calcularGmf(solicitud.valor(), cuenta.exentaGmf()), hoy, limite)
                        .orElse(CodigoError.FONDOS_INSUFICIENTES))
                .defaultIfEmpty(CodigoError.CUENTA_NO_HABILITADA)
                .flatMap(codigo -> rechazar(solicitud, codigo));
    }

    /** El rechazo de negocio tambien se guarda: un reintento del canal recibe el mismo 422. */
    private Mono<Resultado> rechazar(SolicitudValida solicitud, CodigoError codigo) {
        return idempotenciaRepository.completar(solicitud.idempotencyKey(), null, codigo)
                .thenReturn(Resultado.rechazo(codigo));
    }

    private Mono<Resultado> registrar(SolicitudValida solicitud, Cuenta cuenta, long gmf, OffsetDateTime ahora) {
        return transferenciaRepository.siguienteId()
                .flatMap(id -> transferenciaRepository.guardar(Transferencia.builder()
                        .id(id)
                        .cuentaOrigenId(cuenta.id())
                        .cuentaOrigen(cuenta.numero())
                        .bancoDestino(solicitud.bancoDestino())
                        .tipoCuentaDestino(solicitud.tipoCuentaDestino())
                        .cuentaDestino(solicitud.cuentaDestino())
                        .documentoBeneficiario(solicitud.documentoBeneficiario())
                        .valor(solicitud.valor())
                        .gmf(gmf)
                        .estado(EstadoTransferencia.EN_PROCESO)
                        .fechaCreacion(ahora)
                        .fechaActualizacion(ahora)
                        .build()))
                .flatMap(transferencia -> registrarMovimientos(transferencia, ahora)
                        .then(ordenRitRepository.crear(OrdenRit.builder()
                                .transferenciaId(transferencia.id())
                                .cuentaId(cuenta.id())
                                .estado(EstadoOrdenRit.PENDIENTE)
                                .intentos(0)
                                .proximoIntento(ahora)
                                .fechaCreacion(ahora)
                                .build()))
                        .then(idempotenciaRepository.completar(solicitud.idempotencyKey(), transferencia.id(), null))
                        .thenReturn(Resultado.exito(transferencia)));
    }

    private Mono<Void> registrarMovimientos(Transferencia transferencia, OffsetDateTime ahora) {
        Mono<Boolean> debito = movimientoRepository.registrar(
                movimiento(transferencia, TipoMovimiento.DEBITO_TRANSFERENCIA, transferencia.valor(), ahora));
        Mono<Boolean> gmf = transferencia.gmf() > 0
                ? movimientoRepository.registrar(
                        movimiento(transferencia, TipoMovimiento.DEBITO_GMF, transferencia.gmf(), ahora))
                : Mono.just(true);
        return debito.then(gmf).then();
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

    private OffsetDateTime ahora() {
        return OffsetDateTime.now(clock.withZone(parametros.zona()));
    }

    private record Resultado(Transferencia transferencia, CodigoError error) {
        static final Resultado LLAVE_EN_USO = new Resultado(null, null);

        static Resultado exito(Transferencia transferencia) {
            return new Resultado(transferencia, null);
        }

        static Resultado rechazo(CodigoError error) {
            return new Resultado(null, error);
        }
    }
}
