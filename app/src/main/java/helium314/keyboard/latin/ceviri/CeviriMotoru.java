/*
 * CeviriMotoru — cihaz ustu (offline) ceviri.
 *
 * Google ML Kit kullanir: ceviri tamamen telefonda yapilir, ceviri metni
 * hicbir sunucuya gonderilmez. Yalnizca dil modeli ilk kullanimda bir kez
 * indirilir (yaklasik 30 MB), sonrasinda internet gerekmez.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package helium314.keyboard.latin.ceviri;

import android.os.Handler;
import android.os.Looper;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.IdentifiedLanguage;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CeviriMotoru {

    /** Ceviri geri cagrisi (her zaman ana is parcaciginda). */
    public interface Sonuc {
        /** Ara durum bilgisi: "model indiriliyor…", "çevriliyor…" gibi. */
        void durum(String mesaj);

        void basarili(String ceviri, String algilananDil);

        void hata(String mesaj);
    }

    private static final Handler ANA = new Handler(Looper.getMainLooper());

    /**
     * Dil tanima istemcisi tembel olusturulur: ML Kit bilesenleri uygulama acilirken
     * kayit edildigi icin sinif baslatma (<clinit>) sirasinda olusturmak riskli.
     */
    private static LanguageIdentifier dilTanima;

    /** Ayni anda en fazla bu kadar cevirmen bellekte tutulur. */
    private static final int AZAMI_CEVIRMEN = 4;
    private static final Map<String, Translator> CEVIRMENLER =
            new LinkedHashMap<String, Translator>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Translator> enEski) {
                    if (size() > AZAMI_CEVIRMEN) {
                        try {
                            enEski.getValue().close();
                        } catch (Exception ignored) {
                        }
                        return true;
                    }
                    return false;
                }
            };

    private CeviriMotoru() {
    }

    /** Cihazda ceviri yapilabilen diller: {BCP-47 kodu, Turkce ad}. Ada gore sirali. */
    public static List<String[]> diller() {
        final List<String> kodlar = TranslateLanguage.getAllLanguages();
        final Locale tr = new Locale("tr", "TR");
        final List<String[]> liste = new ArrayList<>();
        for (final String kod : kodlar) {
            String ad;
            try {
                ad = new Locale(kod).getDisplayName(tr);
            } catch (Exception e) {
                ad = kod;
            }
            if (ad == null || ad.isEmpty() || ad.equalsIgnoreCase(kod)) {
                ad = kod;
            }
            liste.add(new String[]{kod, ad});
        }
        Collections.sort(liste, (a, b) -> a[1].compareToIgnoreCase(b[1]));
        return liste;
    }

    /** Verilen dil kodu cihaz ustu ceviri tarafindan destekleniyor mu? */
    public static boolean destekliMi(final String kod) {
        if (kod == null) {
            return false;
        }
        try {
            return TranslateLanguage.fromLanguageTag(kod) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Metni cihaz ustunde cevirir.
     *
     * @param metin  cevrilecek metin
     * @param kaynak kaynak dil kodu; "auto" ise cihaz ustu dil tanima ile bulunur
     * @param hedef  hedef dil kodu
     */
    public static void cevir(final String metin, final String kaynak, final String hedef,
                             final Sonuc sonuc) {
        if (metin == null || metin.trim().isEmpty()) {
            ANA.post(() -> sonuc.basarili("", null));
            return;
        }
        final String hedefKod = TranslateLanguage.fromLanguageTag(hedef);
        if (hedefKod == null) {
            ANA.post(() -> sonuc.hata("hedef dil desteklenmiyor: " + hedef));
            return;
        }
        if ("auto".equals(kaynak)) {
            final LanguageIdentifier tanima;
            try {
                tanima = dilTanima();
            } catch (Throwable t) {
                ANA.post(() -> sonuc.hata("dil tanıma başlatılamadı: " + t));
                return;
            }
            ANA.post(() -> sonuc.durum("dil algılanıyor…"));
            tanima.identifyPossibleLanguages(metin)
                    .addOnSuccessListener(liste -> {
                        String bulunan = null;
                        if (liste != null) {
                            for (final IdentifiedLanguage dil : liste) {
                                if (TranslateLanguage.fromLanguageTag(dil.getLanguageTag()) != null) {
                                    bulunan = dil.getLanguageTag();
                                    break;
                                }
                            }
                        }
                        if (bulunan == null) {
                            sonuc.hata("kaynak dil algılanamadı — dili elle seçin");
                            return;
                        }
                        cevirDilli(metin, bulunan, hedefKod, sonuc);
                    })
                    .addOnFailureListener(e ->
                            sonuc.hata("dil algılanamadı: " + mesaj(e)));
            return;
        }
        final String kaynakKod = TranslateLanguage.fromLanguageTag(kaynak);
        if (kaynakKod == null) {
            ANA.post(() -> sonuc.hata("kaynak dil desteklenmiyor: " + kaynak));
            return;
        }
        cevirDilli(metin, kaynakKod, hedefKod, sonuc);
    }

    private static synchronized LanguageIdentifier dilTanima() {
        if (dilTanima == null) {
            dilTanima = LanguageIdentification.getClient();
        }
        if (dilTanima == null) {
            throw new IllegalStateException("dil tanıma istemcisi oluşturulamadı");
        }
        return dilTanima;
    }

    /** Secilen dil cifti icin modeli indirir (gerekiyorsa) ve cevirir. */
    private static void cevirDilli(final String metin, final String kaynakKod,
                                   final String hedefKod, final Sonuc sonuc) {
        if (kaynakKod.equals(hedefKod)) {
            ANA.post(() -> sonuc.basarili(metin, kaynakKod));
            return;
        }
        final Translator cevirmen;
        try {
            cevirmen = cevirmenAl(kaynakKod, hedefKod);
        } catch (Throwable e) {
            // ML Kit bileseni yuklenemezse (R8/eksik model) klavye cokmesin
            ANA.post(() -> sonuc.hata("çevirmen açılamadı: " + e));
            return;
        }
        ANA.post(() -> sonuc.durum("dil modeli hazırlanıyor…"));
        cevirmen.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(v -> {
                    sonuc.durum("çevriliyor…");
                    cevirmen.translate(metin)
                            .addOnSuccessListener(ceviri ->
                                    sonuc.basarili(ceviri, kaynakKod))
                            .addOnFailureListener(e ->
                                    sonuc.hata("çeviri hatası: " + mesaj(e)));
                })
                .addOnFailureListener(e ->
                        sonuc.hata("dil modeli indirilemedi: " + mesaj(e)));
    }

    private static synchronized Translator cevirmenAl(final String kaynakKod,
                                                      final String hedefKod) {
        final String anahtar = kaynakKod + "|" + hedefKod;
        Translator mevcut = CEVIRMENLER.get(anahtar);
        if (mevcut != null) {
            return mevcut;
        }
        final TranslatorOptions secenekler = new TranslatorOptions.Builder()
                .setSourceLanguage(kaynakKod)
                .setTargetLanguage(hedefKod)
                .build();
        mevcut = Translation.getClient(secenekler);
        CEVIRMENLER.put(anahtar, mevcut);
        return mevcut;
    }

    private static String mesaj(final Exception e) {
        final String m = e == null ? null : e.getMessage();
        return m == null || m.isEmpty() ? (e == null ? "bilinmeyen hata" : e.getClass().getSimpleName()) : m;
    }
}
