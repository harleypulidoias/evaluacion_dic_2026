package co.com.bancoandino.transferencias.model.cuenta;

import lombok.Builder;

import java.time.LocalDate;

@Builder(toBuilder = true)
public record Cuenta(
        Long id,
        String numero,
        TipoTitular tipoTitular,
        long saldoContable,
        long valorEnCanje,
        long valorCongelado,
        boolean exentaGmf,
        EstadoCuenta estado,
        long transferidoDia,
        LocalDate fechaTransferidoDia) {

    /** Saldo contable menos valor en canje menos valor congelado (glosario 4.3). */
    public long saldoDisponible() {
        return saldoContable - valorEnCanje - valorCongelado;
    }

    /** Valor transferido a otros bancos en el dia indicado; se reinicia al cambiar de dia. */
    public long transferidoEn(LocalDate dia) {
        return dia.equals(fechaTransferidoDia) ? transferidoDia : 0L;
    }

    public boolean estaActiva() {
        return estado == EstadoCuenta.ACTIVA;
    }
}
