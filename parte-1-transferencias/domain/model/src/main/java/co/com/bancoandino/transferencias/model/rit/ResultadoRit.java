package co.com.bancoandino.transferencias.model.rit;

public record ResultadoRit(String referenciaRit, EstadoRit estado, String motivo) {

    public enum EstadoRit {
        ACEPTADA,
        RECHAZADA
    }

    public boolean aceptada() {
        return estado == EstadoRit.ACEPTADA;
    }
}
