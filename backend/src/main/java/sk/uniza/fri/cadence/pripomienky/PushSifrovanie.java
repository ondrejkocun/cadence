package sk.uniza.fri.cadence.pripomienky;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Kryptografia Web Push len s JDK: šifrovanie obsahu pre prehliadač (RFC 8291, aes128gcm) a podpis servera
 * VAPID (RFC 8292). Push služba prehliadača obsah oznámenia nevidí.
 */
final class PushSifrovanie {

    private static final Base64.Encoder KODER = Base64.getUrlEncoder().withoutPadding();
    private static final int VELKOST_ZAZNAMU = 4096;
    /** Obsah s hlavičkou a značkou GCM sa musí zmestiť do jedného záznamu. */
    static final int MAX_OBSAH = 3000;

    private PushSifrovanie() {
    }

    static KeyPair novyPar() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            return g.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] zasifruj(byte[] obsah, String p256dh, String auth) throws GeneralSecurityException {
        byte[] sol = new byte[16];
        new SecureRandom().nextBytes(sol);
        return zasifruj(obsah, z64(p256dh), z64(auth), novyPar(), sol);
    }

    static byte[] zasifruj(byte[] obsah, byte[] klucPrehliadaca, byte[] auth, KeyPair docasny, byte[] sol) throws GeneralSecurityException {
        if (obsah.length > MAX_OBSAH) {
            throw new IllegalArgumentException("Oznámenie je príliš dlhé.");
        }
        KeyAgreement dohoda = KeyAgreement.getInstance("ECDH");
        dohoda.init(docasny.getPrivate());
        dohoda.doPhase(verejny(klucPrehliadaca), true);
        byte[] klucServera = bod((ECPublicKey) docasny.getPublic());
        byte[] ikm = hkdf(auth, dohoda.generateSecret(), spoj(ascii("WebPush: info\0"), klucPrehliadaca, klucServera), 32);
        byte[] cek = hkdf(sol, ikm, ascii("Content-Encoding: aes128gcm\0"), 16);
        byte[] nonce = hkdf(sol, ikm, ascii("Content-Encoding: nonce\0"), 12);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] sifra = c.doFinal(spoj(obsah, new byte[] {2})); // 2 = posledný záznam
        return ByteBuffer.allocate(16 + 4 + 1 + klucServera.length + sifra.length)
            .put(sol).putInt(VELKOST_ZAZNAMU).put((byte) klucServera.length).put(klucServera).put(sifra).array();
    }

    /** Token JWT podpísaný ES256, ktorým sa server preukáže push službe. */
    static String vapid(String adresaSluzby, String predmet, long platiDoS, PrivateKey kluc) throws GeneralSecurityException {
        String obsah = do64("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8)) + "."
            + do64(("{\"aud\":\"" + adresaSluzby + "\",\"exp\":" + platiDoS + ",\"sub\":\"" + predmet + "\"}").getBytes(StandardCharsets.UTF_8));
        Signature s = Signature.getInstance("SHA256withECDSAinP1363Format");
        s.initSign(kluc);
        s.update(ascii(obsah));
        return obsah + "." + do64(s.sign());
    }

    /** HKDF-SHA-256 s výstupom najviac 32 bajtov (jedno kolo). */
    private static byte[] hkdf(byte[] sol, byte[] vstup, byte[] info, int dlzka) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(hmac(sol, vstup), spoj(info, new byte[] {1})), dlzka);
    }

    private static byte[] hmac(byte[] kluc, byte[] data) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(kluc, "HmacSHA256"));
        return m.doFinal(data);
    }

    /** Nekomprimovaný bod krivky P-256 (65 bajtov); bod mimo krivky sa odmietne. */
    static ECPublicKey verejny(byte[] bod) throws GeneralSecurityException {
        if (bod.length != 65 || bod[0] != 4) {
            throw new GeneralSecurityException("Neplatný verejný kľúč.");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(bod, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(bod, 33, 65));
        ECParameterSpec p = parametre();
        BigInteger prvocislo = ((ECFieldFp) p.getCurve().getField()).getP();
        BigInteger prava = x.pow(3).add(p.getCurve().getA().multiply(x)).add(p.getCurve().getB()).mod(prvocislo);
        if (x.compareTo(prvocislo) >= 0 || y.compareTo(prvocislo) >= 0 || !y.multiply(y).mod(prvocislo).equals(prava)) {
            throw new GeneralSecurityException("Neplatný verejný kľúč.");
        }
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), p));
    }

    static ECPrivateKey sukromny(byte[] s) throws GeneralSecurityException {
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, s), parametre()));
    }

    static byte[] bod(ECPublicKey k) {
        return spoj(new byte[] {4}, dlzka32(k.getW().getAffineX()), dlzka32(k.getW().getAffineY()));
    }

    static byte[] dlzka32(BigInteger n) {
        byte[] b = n.toByteArray();
        byte[] v = new byte[32];
        int pocet = Math.min(32, b.length);
        System.arraycopy(b, b.length - pocet, v, 32 - pocet, pocet);
        return v;
    }

    private static ECParameterSpec parametre() throws GeneralSecurityException {
        AlgorithmParameters a = AlgorithmParameters.getInstance("EC");
        a.init(new ECGenParameterSpec("secp256r1"));
        return a.getParameterSpec(ECParameterSpec.class);
    }

    static String do64(byte[] b) {
        return KODER.encodeToString(b);
    }

    static byte[] z64(String s) {
        return Base64.getUrlDecoder().decode(s);
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] spoj(byte[]... casti) {
        ByteBuffer b = ByteBuffer.allocate(Arrays.stream(casti).mapToInt(c -> c.length).sum());
        Arrays.stream(casti).forEach(b::put);
        return b.array();
    }
}
