/*
 * CeviriMotoru — yazarken ceviri icin ceviri arka ucu.
 *
 * Iki motor desteklenir:
 *   1) Google "gtx" ucu (anahtar gerektirmez)
 *   2) LibreTranslate (kendi sunucunuzu girmek isterseniz)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package helium314.keyboard.latin.ceviri;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CeviriMotoru {

    /** Ceviri sonucu geri cagrisi (her zaman ana is parcaciginda). */
    public interface Sonuc {
        void basarili(String ceviri, String algilananDil);

        void hata(String mesaj);
    }

    private static final ExecutorService HAVUZ = Executors.newSingleThreadExecutor(r -> {
        final Thread t = new Thread(r, "ceviri-motoru");
        t.setDaemon(true);
        return t;
    });
    private static final Handler ANA = new Handler(Looper.getMainLooper());

    /** Kucuk bir bellek onbellegi: ayni metni tekrar tekrar cevirmeyelim. */
    private static final Map<String, String> ONBELLEK =
            new LinkedHashMap<String, String>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> enEski) {
                    return size() > 160;
                }
            };

    private static final String[] GTX_HOSTLARI = {
            "translate.googleapis.com",
            "www.google.com",
    };

    private CeviriMotoru() {
    }

    /**
     * Metni cevirir. Once hizli/anahtarsiz Google ucu denenir, olmazsa (yapilandirilmissa)
     * LibreTranslate sunucusu denenir.
     *
     * @param metin       cevrilecek metin
     * @param kaynak      kaynak dil kodu; "auto" ise otomatik algilanir
     * @param hedef       hedef dil kodu (en, tr, de ...)
     * @param libreUrl    LibreTranslate sunucu adresi (bos olabilir)
     * @param libreAnahtar LibreTranslate API anahtari (bos olabilir)
     */
    public static void cevir(final String metin, final String kaynak, final String hedef,
                             final String libreUrl, final String libreAnahtar,
                             final Sonuc sonuc) {
        final String kaynakDil = (kaynak == null || kaynak.trim().isEmpty()) ? "auto" : kaynak;
        final String anahtar = kaynakDil + "\u0001" + hedef + "\u0001" + metin;
        final String onbellekten = onbellekAl(anahtar);
        if (onbellekten != null) {
            final int ayrac = onbellekten.indexOf('\u0002');
            final String algilanan = ayrac < 0 ? null : onbellekten.substring(0, ayrac);
            final String ceviri = ayrac < 0 ? onbellekten : onbellekten.substring(ayrac + 1);
            ANA.post(() -> sonuc.basarili(ceviri, algilanan));
            return;
        }
        HAVUZ.execute(() -> {
            String ceviri = null;
            String algilanan = null;
            String sonHata = "bilinmeyen hata";
            for (final String host : GTX_HOSTLARI) {
                try {
                    final String[] r = googleDene(host, metin, kaynakDil, hedef);
                    ceviri = r[0];
                    algilanan = r[1];
                    break;
                } catch (Exception e) {
                    sonHata = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
            }
            if (ceviri == null && libreUrl != null && !libreUrl.trim().isEmpty()) {
                try {
                    final String[] r = libreDene(libreUrl.trim(), libreAnahtar, metin, kaynakDil, hedef);
                    ceviri = r[0];
                    algilanan = r[1];
                } catch (Exception e) {
                    sonHata = "LibreTranslate: " + e.getMessage();
                }
            }
            if (ceviri == null) {
                final String mesaj = sonHata;
                ANA.post(() -> sonuc.hata(mesaj));
                return;
            }
            onbellekKoy(anahtar, (algilanan == null ? "" : algilanan) + "\u0002" + ceviri);
            final String c = ceviri;
            final String a = algilanan;
            ANA.post(() -> sonuc.basarili(c, a));
        });
    }

    public static void onbellegiTemizle() {
        synchronized (ONBELLEK) {
            ONBELLEK.clear();
        }
    }

    private static String onbellekAl(final String anahtar) {
        synchronized (ONBELLEK) {
            return ONBELLEK.get(anahtar);
        }
    }

    private static void onbellekKoy(final String anahtar, final String deger) {
        synchronized (ONBELLEK) {
            ONBELLEK.put(anahtar, deger);
        }
    }

    // ---------------------------------------------------------------- Google

    private static String[] googleDene(final String host, final String metin,
                                       final String kaynak, final String hedef)
            throws Exception {
        final String url = "https://" + host + "/translate_a/single?client=gtx&sl="
                + URLEncoder.encode(kaynak, "UTF-8") + "&tl="
                + URLEncoder.encode(hedef, "UTF-8") + "&dt=t&q="
                + URLEncoder.encode(metin, "UTF-8");
        final String govde = httpMetin(url, null, null);
        final JSONArray kok = new JSONArray(govde);
        final JSONArray cumleler = kok.getJSONArray(0);
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cumleler.length(); i++) {
            final JSONArray parca = cumleler.optJSONArray(i);
            if (parca != null) {
                sb.append(parca.optString(0, ""));
            }
        }
        if (sb.length() == 0) {
            throw new Exception("bos ceviri");
        }
        String algilanan = null;
        if (kok.length() > 2) {
            algilanan = kok.optString(2, null);
            if (algilanan != null && algilanan.isEmpty()) {
                algilanan = null;
            }
        }
        return new String[]{sb.toString(), algilanan};
    }

    // -------------------------------------------------------- LibreTranslate

    private static String[] libreDene(final String adres, final String apiAnahtari,
                                      final String metin, final String kaynak, final String hedef)
            throws Exception {
        String url = adres;
        if (!url.contains("/translate")) {
            url = (url.endsWith("/") ? url : url + "/") + "translate";
        }
        final JSONObject istek = new JSONObject();
        istek.put("q", metin);
        istek.put("source", kaynak);
        istek.put("target", hedef);
        istek.put("format", "text");
        if (apiAnahtari != null && !apiAnahtari.trim().isEmpty()) {
            istek.put("api_key", apiAnahtari.trim());
        }
        final String govde = httpMetin(url, "application/json",
                istek.toString().getBytes(StandardCharsets.UTF_8));
        final JSONObject kok = new JSONObject(govde);
        final String ceviri = kok.optString("translatedText", null);
        if (ceviri == null || ceviri.isEmpty()) {
            throw new Exception("bos ceviri");
        }
        final JSONObject algilama = kok.optJSONObject("detectedLanguage");
        final String algilanan = algilama == null ? null : algilama.optString("language", null);
        return new String[]{ceviri, algilanan};
    }

    // ------------------------------------------------------------------ HTTP

    private static String httpMetin(final String adres, final String icerikTuru, final byte[] govde)
            throws Exception {
        final HttpURLConnection baglanti = (HttpURLConnection) new URL(adres).openConnection();
        try {
            baglanti.setConnectTimeout(8000);
            baglanti.setReadTimeout(12000);
            baglanti.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36");
            baglanti.setRequestProperty("Accept", "application/json,text/plain,*/*");
            if (govde != null) {
                baglanti.setRequestMethod("POST");
                baglanti.setDoOutput(true);
                baglanti.setRequestProperty("Content-Type",
                        icerikTuru == null ? "application/json" : icerikTuru);
                try (OutputStream os = baglanti.getOutputStream()) {
                    os.write(govde);
                    os.flush();
                }
            }
            final int kod = baglanti.getResponseCode();
            if (kod < 200 || kod >= 300) {
                throw new Exception("HTTP " + kod);
            }
            try (InputStream giris = baglanti.getInputStream()) {
                final ByteArrayOutputStream cikis = new ByteArrayOutputStream();
                final byte[] tampon = new byte[8192];
                int okunan;
                while ((okunan = giris.read(tampon)) > 0) {
                    cikis.write(tampon, 0, okunan);
                }
                return new String(cikis.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            baglanti.disconnect();
        }
    }
}
