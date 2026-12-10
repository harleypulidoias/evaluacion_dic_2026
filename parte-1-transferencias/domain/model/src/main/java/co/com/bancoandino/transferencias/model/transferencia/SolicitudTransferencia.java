package co.com.bancoandino.transferencias.model.transferencia;

import co.com.bancoandino.transferencias.model.commons.BusinessException;
import co.com.bancoandino.transferencias.model.commons.CodigoError;
import co.com.bancoandino.transferencias.model.commons.Enmascarador;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Solicitud tal como llega del canal, antes de validar. El valor llega como BigDecimal para
 * poder rechazar decimales en vez de truncarlos.
 */
public record SolicitudTransferencia(
        String idempotencyKey,
        String cuentaOrigen,
        String bancoDestino,
        String tipoCuentaDestino,
        String cuentaDestino,
        String documentoBeneficiario,
        BigDecimal valor) {

    private static final Pattern UUID_PATRON =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final Pattern CUENTA_ORIGEN = Pattern.compile("^[0-9-]{1,20}$");
    private static final Pattern BANCO = Pattern.compile("^\\d{4}$");
    private static final Pattern CUENTA_DESTINO = Pattern.compile("^\\d{8,20}$");
    private static final Pattern DOCUMENTO = Pattern.compile("^\\d{5,15}$");
    private static final BigDecimal VALOR_MAXIMO = new BigDecimal("999999999999999");

    /** Valida formato y devuelve los datos normalizados. Lanza DATOS_INVALIDOS indicando el campo. */
    public SolicitudValida validar() {
        if (idempotencyKey == null || !UUID_PATRON.matcher(idempotencyKey).matches()) {
            throw invalido("El encabezado Idempotency-Key es obligatorio y debe ser un UUID");
        }
        requerir(cuentaOrigen, CUENTA_ORIGEN, "cuenta_origen");
        requerir(bancoDestino, BANCO, "banco_destino debe tener 4 digitos");
        TipoCuentaDestino tipo = tipoCuenta();
        requerir(cuentaDestino, CUENTA_DESTINO, "cuenta_destino debe tener entre 8 y 20 digitos");
        requerir(documentoBeneficiario, DOCUMENTO, "documento_beneficiario debe tener entre 5 y 15 digitos");
        long valorEntero = valorEntero();
        return new SolicitudValida(UUID.fromString(idempotencyKey).toString(), cuentaOrigen, bancoDestino, tipo,
                cuentaDestino, documentoBeneficiario, valorEntero, huella(tipo, valorEntero));
    }

    private TipoCuentaDestino tipoCuenta() {
        try {
            return TipoCuentaDestino.valueOf(tipoCuentaDestino);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw invalido("tipo_cuenta_destino debe ser AHORROS o CORRIENTE");
        }
    }

    private long valorEntero() {
        if (valor == null || valor.signum() <= 0 || valor.compareTo(VALOR_MAXIMO) > 0
                || valor.stripTrailingZeros().scale() > 0) {
            throw invalido("valor debe ser un entero mayor que cero, sin decimales");
        }
        return valor.longValueExact();
    }

    /** Huella SHA-256 de los campos normalizados para detectar reuso de la llave con otro cuerpo. */
    private String huella(TipoCuentaDestino tipo, long valorEntero) {
        String canonico = String.join("|", cuentaOrigen, bancoDestino, tipo.name(), cuentaDestino,
                documentoBeneficiario, Long.toString(valorEntero));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonico.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static void requerir(String valor, Pattern patron, String mensaje) {
        if (valor == null || !patron.matcher(valor).matches()) {
            throw invalido(mensaje);
        }
    }

    private static BusinessException invalido(String mensaje) {
        return new BusinessException(CodigoError.DATOS_INVALIDOS, mensaje);
    }

    @Override
    public String toString() {
        return "SolicitudTransferencia[cuentaOrigen=" + cuentaOrigen + ", bancoDestino=" + bancoDestino
                + ", cuentaDestino=" + Enmascarador.enmascarar(cuentaDestino)
                + ", documentoBeneficiario=" + Enmascarador.enmascarar(documentoBeneficiario)
                + ", valor=" + valor + "]";
    }

    public record SolicitudValida(
            String idempotencyKey,
            String cuentaOrigen,
            String bancoDestino,
            TipoCuentaDestino tipoCuentaDestino,
            String cuentaDestino,
            String documentoBeneficiario,
            long valor,
            String huella) {

        @Override
        public String toString() {
            return "SolicitudValida[cuentaOrigen=" + cuentaOrigen + ", bancoDestino=" + bancoDestino
                    + ", cuentaDestino=" + Enmascarador.enmascarar(cuentaDestino)
                    + ", documentoBeneficiario=" + Enmascarador.enmascarar(documentoBeneficiario)
                    + ", valor=" + valor + "]";
        }
    }
}
