package sk.uniza.fri.cadence.pripomienky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class PushTest {

    /** Príklad z RFC 8291, príloha A. */
    @Test
    void sifrovaniePodlaRfc8291() throws Exception {
        byte[] server = PushSifrovanie.z64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        KeyPair docasny = new KeyPair(PushSifrovanie.verejny(server),
            PushSifrovanie.sukromny(PushSifrovanie.z64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")));
        byte[] sprava = PushSifrovanie.zasifruj("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
            PushSifrovanie.z64("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
            PushSifrovanie.z64("BTBZMqHH6r4Tts7J_aSIgg"), docasny, PushSifrovanie.z64("DGv6ra1nlYgDCS1FRnbzlw"));
        assertThat(PushSifrovanie.do64(sprava)).isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLoc"
            + "InmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void vapidMaPlatnyPodpis() throws Exception {
        KeyPair p = PushSifrovanie.novyPar();
        String[] jwt = PushSifrovanie.vapid("https://fcm.googleapis.com", "https://cadence.example", 1_800_000_000L, p.getPrivate()).split("\\.");
        Signature s = Signature.getInstance("SHA256withECDSAinP1363Format");
        s.initVerify(p.getPublic());
        s.update((jwt[0] + "." + jwt[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(s.verify(PushSifrovanie.z64(jwt[2]))).isTrue();
        assertThat(new String(PushSifrovanie.z64(jwt[1]))).contains("\"aud\":\"https://fcm.googleapis.com\"");
    }

    @Test
    void volajuSaLenPushSluzbyPrehliadacov() {
        assertThat(PushSluzba.povolenaAdresa("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(PushSluzba.povolenaAdresa("https://updates.push.services.mozilla.com/wpush/v2/abc")).isTrue();
        assertThat(PushSluzba.povolenaAdresa("https://web.push.apple.com/abc")).isTrue();
        for (String zla : new String[] {"http://fcm.googleapis.com/x", "https://localhost/x", "https://fcm.googleapis.com.utocnik.sk/x",
            "https://utocnikfcm.googleapis.com/x", "https://fcm.googleapis.com@10.0.0.1/x", "https://fcm.googleapis.com:8443/x", "nezmysel"}) {
            assertThat(PushSluzba.povolenaAdresa(zla)).as(zla).isFalse();
        }
    }

    @Test
    void neplatnyKlucSaOdmietne() {
        byte[] mimoKrivky = new byte[65];
        mimoKrivky[0] = 4;
        mimoKrivky[1] = 1;
        assertThatThrownBy(() -> PushSifrovanie.verejny(mimoKrivky)).isInstanceOf(java.security.GeneralSecurityException.class);
    }

    @Test
    void casPripomienky() {
        LocalTime sedem = LocalTime.of(7, 0);
        assertThat(PripomienkyJob.nastalCas(LocalDateTime.of(2026, 12, 21, 6, 59), sedem)).isFalse();
        assertThat(PripomienkyJob.nastalCas(LocalDateTime.of(2026, 12, 21, 7, 0), sedem)).isTrue();
        assertThat(PripomienkyJob.nastalCas(LocalDateTime.of(2026, 12, 21, 9, 1), sedem)).isFalse();
    }
}
