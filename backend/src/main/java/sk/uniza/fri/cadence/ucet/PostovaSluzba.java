package sk.uniza.fri.cadence.ucet;

import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

/**
 * Odosielanie e-mailov (obnova hesla) cez server SMTP so STARTTLS. Bez nastaveného servera (MAIL_HOST)
 * a odosielateľa (MAIL_FROM) je vypnuté.
 */
@Service
public class PostovaSluzba {

    private final JavaMailSenderImpl odosielac = new JavaMailSenderImpl();
    private final String odosielatel;
    private final boolean nastavena;

    public PostovaSluzba(@Value("${cadence.mail.host:}") String host, @Value("${cadence.mail.port:587}") int port,
                         @Value("${cadence.mail.pouzivatel:}") String pouzivatel, @Value("${cadence.mail.heslo:}") String heslo,
                         @Value("${cadence.mail.odosielatel:}") String odosielatel) {
        this.odosielatel = odosielatel;
        this.nastavena = !host.isBlank() && !odosielatel.isBlank();
        odosielac.setHost(host);
        odosielac.setPort(port);
        odosielac.setDefaultEncoding("UTF-8");
        if (!pouzivatel.isBlank()) {
            odosielac.setUsername(pouzivatel);
            odosielac.setPassword(heslo);
        }
        Properties p = odosielac.getJavaMailProperties();
        p.put("mail.smtp.auth", String.valueOf(!pouzivatel.isBlank()));
        p.put("mail.smtp.starttls.enable", "true");
        p.put("mail.smtp.connectiontimeout", "10000");
        p.put("mail.smtp.timeout", "10000");
    }

    public boolean jeNastavena() {
        return nastavena;
    }

    public void posli(String komu, String predmet, String text) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(odosielatel);
        m.setTo(komu);
        m.setSubject(predmet);
        m.setText(text);
        odosielac.send(m);
    }
}
