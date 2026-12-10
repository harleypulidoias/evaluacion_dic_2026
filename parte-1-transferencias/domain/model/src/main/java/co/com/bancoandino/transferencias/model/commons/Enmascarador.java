package co.com.bancoandino.transferencias.model.commons;

/**
 * Deja visibles solo los 4 ultimos caracteres (seccion 6 del enunciado).
 */
public final class Enmascarador {

    private static final int VISIBLES = 4;
    private static final String MASCARA = "****";

    private Enmascarador() {
    }

    public static String enmascarar(String valor) {
        if (valor == null || valor.isEmpty()) {
            return valor;
        }
        if (valor.length() <= VISIBLES) {
            return MASCARA;
        }
        return MASCARA + valor.substring(valor.length() - VISIBLES);
    }
}
