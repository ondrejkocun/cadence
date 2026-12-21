package sk.uniza.fri.cadence.evidencia;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import sk.uniza.fri.cadence.spolocne.Cas;

/** Parser XML súboru GPX – trasové body s časom, výškou a rozšíreniami pre tep a výkon. */
@Component
public class GpxParser implements ParserSuboru {

    private static final double POLOMER_ZEME_M = 6_371_000;

    @Override
    public boolean podporuje(String pripona) {
        return "gpx".equalsIgnoreCase(pripona);
    }

    @Override
    public UdajeAktivity parsuj(byte[] data) {
        NodeList body;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            body = b.parse(new ByteArrayInputStream(data)).getElementsByTagNameNS("*", "trkpt");
            if (body.getLength() == 0) {
                body = b.parse(new ByteArrayInputStream(data)).getElementsByTagName("trkpt");
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Súbor nie je platný súbor GPX.");
        }

        List<Vzorky.Bod> vykon = new ArrayList<>();
        List<Vzorky.Bod> tep = new ArrayList<>();
        List<UdajeAktivity.Poloha> trasa = new ArrayList<>();
        Instant prvy = null;
        Instant posledny = null;
        double vzdialenost = 0;
        double stupanie = 0;
        Double referencnaVyska = null;
        double[] predosly = null;

        for (int i = 0; i < body.getLength(); i++) {
            Element bod = (Element) body.item(i);
            double lat = Double.parseDouble(bod.getAttribute("lat"));
            double lon = Double.parseDouble(bod.getAttribute("lon"));
            if (predosly != null) {
                vzdialenost += haversine(predosly[0], predosly[1], lat, lon);
            }
            predosly = new double[] {lat, lon};
            trasa.add(new UdajeAktivity.Poloha(lat, lon));

            String cas = text(bod, "time");
            Instant t = cas == null ? null : Instant.parse(cas.trim());
            if (t != null) {
                prvy = prvy == null ? t : prvy;
                posledny = t;
            }
            String ele = text(bod, "ele");
            if (ele != null) {
                double vyska = Double.parseDouble(ele.trim());
                if (referencnaVyska == null || vyska < referencnaVyska) {
                    referencnaVyska = vyska;
                } else if (vyska - referencnaVyska >= 3) {
                    stupanie += vyska - referencnaVyska;
                    referencnaVyska = vyska;
                }
            }
            if (t != null) {
                String hr = text(bod, "hr");
                if (hr != null) {
                    tep.add(new Vzorky.Bod(t.getEpochSecond(), (int) Math.round(Double.parseDouble(hr.trim()))));
                }
                String w = text(bod, "power");
                if (w != null) {
                    vykon.add(new Vzorky.Bod(t.getEpochSecond(), (int) Math.round(Double.parseDouble(w.trim()))));
                }
            }
        }
        if (prvy == null || posledny == null || !posledny.isAfter(prvy)) {
            throw new IllegalArgumentException("Súbor GPX neobsahuje trasové body s časom.");
        }
        return new UdajeAktivity(Cas.miestny(prvy), (int) (posledny.getEpochSecond() - prvy.getEpochSecond()),
            (int) Math.round(vzdialenost), (int) Math.round(stupanie),
            Vzorky.poSekundach(vykon), Vzorky.poSekundach(tep), null, null, null).sTrasou(trasa);
    }

    /** Text prvého potomka s daným lokálnym menom (aj s prefixom, napr. gpxtpx:hr). */
    private static String text(Element e, String lokalneMeno) {
        NodeList vsetky = e.getElementsByTagName("*");
        for (int i = 0; i < vsetky.getLength(); i++) {
            Node n = vsetky.item(i);
            String meno = n.getLocalName() != null ? n.getLocalName() : n.getNodeName();
            int dvojbodka = meno.indexOf(':');
            if (dvojbodka >= 0) {
                meno = meno.substring(dvojbodka + 1);
            }
            if (meno.equalsIgnoreCase(lokalneMeno)) {
                return n.getTextContent();
            }
        }
        return null;
    }

    static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * POLOMER_ZEME_M * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
