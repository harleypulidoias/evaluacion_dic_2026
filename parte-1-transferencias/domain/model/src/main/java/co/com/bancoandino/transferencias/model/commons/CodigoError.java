package co.com.bancoandino.transferencias.model.commons;

/**
 * Codigos de error de negocio. El tipo permite a la capa de entrada traducirlos a HTTP
 * sin que el dominio conozca el protocolo.
 */
public enum CodigoError {
    DATOS_INVALIDOS(Tipo.VALIDACION, "Los datos de la solicitud no son validos"),
    CUENTA_NO_HABILITADA(Tipo.VALIDACION, "La cuenta de origen no esta habilitada para transferir"),
    LIMITE_DIARIO(Tipo.VALIDACION, "La transferencia supera el limite diario de la cuenta"),
    FONDOS_INSUFICIENTES(Tipo.VALIDACION, "La cuenta no tiene saldo disponible para cubrir el debito"),
    IDEMPOTENCIA_EN_CONFLICTO(Tipo.CONFLICTO, "La Idempotency-Key ya se uso con una solicitud distinta"),
    TRANSFERENCIA_NO_ENCONTRADA(Tipo.NO_ENCONTRADO, "La transferencia no existe"),
    CUENTA_NO_ENCONTRADA(Tipo.NO_ENCONTRADO, "La cuenta no existe");

    public enum Tipo { VALIDACION, CONFLICTO, NO_ENCONTRADO }

    private final Tipo tipo;
    private final String mensaje;

    CodigoError(Tipo tipo, String mensaje) {
        this.tipo = tipo;
        this.mensaje = mensaje;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public String getMensaje() {
        return mensaje;
    }
}
