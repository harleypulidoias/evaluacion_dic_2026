package co.com.bancoandino.transferencias.model.commons;

/**
 * Error de negocio esperado. El mensaje nunca debe contener datos sensibles sin enmascarar.
 */
public class BusinessException extends RuntimeException {

    private final CodigoError codigo;

    public BusinessException(CodigoError codigo) {
        this(codigo, codigo.getMensaje());
    }

    public BusinessException(CodigoError codigo, String mensaje) {
        super(mensaje, null, false, false);
        this.codigo = codigo;
    }

    public CodigoError getCodigo() {
        return codigo;
    }
}
