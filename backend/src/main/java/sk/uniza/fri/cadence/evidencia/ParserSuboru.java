package sk.uniza.fri.cadence.evidencia;

/** Prevod súboru s aktivitou na UdajeAktivity – návrhový vzor Strategy. */
public interface ParserSuboru {
    boolean podporuje(String pripona);

    UdajeAktivity parsuj(byte[] data);
}
