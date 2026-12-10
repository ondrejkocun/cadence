package sk.uniza.fri.cadence.spolocne;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Šifrovanie prístupových tokenov externých platforiem algoritmom AES-GCM (NFR-03). */
@Component
public class TokenSifrovanie {

    private static final int IV_DLZKA = 12;
    private final SecretKeySpec kluc;
    private final SecureRandom nahoda = new SecureRandom();

    public TokenSifrovanie(@Value("${cadence.token-kluc}") String tajomstvo) {
        this.kluc = new SecretKeySpec(SecurityConfig.sha256(tajomstvo), "AES");
    }

    public String zasifruj(String text) {
        try {
            byte[] iv = new byte[IV_DLZKA];
            nahoda.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, kluc, new GCMParameterSpec(128, iv));
            byte[] sifra = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + sifra.length).put(iv).put(sifra).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Šifrovanie tokenu zlyhalo", e);
        }
    }

    public String desifruj(String zasifrovane) {
        try {
            byte[] vsetko = Base64.getDecoder().decode(zasifrovane);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, kluc, new GCMParameterSpec(128, vsetko, 0, IV_DLZKA));
            return new String(c.doFinal(vsetko, IV_DLZKA, vsetko.length - IV_DLZKA), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Dešifrovanie tokenu zlyhalo", e);
        }
    }
}
