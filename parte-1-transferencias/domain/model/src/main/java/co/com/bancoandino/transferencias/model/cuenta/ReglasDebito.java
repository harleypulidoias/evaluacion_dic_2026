package co.com.bancoandino.transferencias.model.cuenta;

import co.com.bancoandino.transferencias.model.commons.CodigoError;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Reglas puras del debito. Se usan para responder rapido y para diagnosticar por que el
 * UPDATE condicional (fuente de verdad ante concurrencia) no afecto ninguna fila.
 */
public final class ReglasDebito {

    public static final long LIMITE_DIARIO_NATURAL = 10_000_000L;
    private static final long GMF_POR_MIL = 4L;

    private ReglasDebito() {
    }

    /** GMF = 4 por mil del valor, redondeado al peso (HALF_UP); 0 si la cuenta es exenta. */
    public static long calcularGmf(long valor, boolean exenta) {
        if (exenta) {
            return 0L;
        }
        return Math.addExact(Math.multiplyExact(valor, GMF_POR_MIL), 500L) / 1000L;
    }

    /**
     * Precedencia: cuenta habilitada, limite diario (solo NATURAL, sin GMF) y fondos (valor + GMF).
     */
    public static Optional<CodigoError> validar(Cuenta cuenta, long valor, long gmf, LocalDate hoy, long limiteDiario) {
        if (cuenta == null || !cuenta.estaActiva()) {
            return Optional.of(CodigoError.CUENTA_NO_HABILITADA);
        }
        if (cuenta.tipoTitular() == TipoTitular.NATURAL && cuenta.transferidoEn(hoy) + valor > limiteDiario) {
            return Optional.of(CodigoError.LIMITE_DIARIO);
        }
        if (valor + gmf > cuenta.saldoDisponible()) {
            return Optional.of(CodigoError.FONDOS_INSUFICIENTES);
        }
        return Optional.empty();
    }
}
