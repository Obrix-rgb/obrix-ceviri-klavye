/*
 * CeviriSeridi — klavyenin ustunde duran, yazarken ceviri yapan serit.
 *
 * Iki calisma kipi vardir:
 *   - Canli (varsayilan): yazilan metin alanda ceviriyle degistirilir (Gboard/Google
 *     Ceviri'deki "yazarken cevir" gibi). Kaynak metin bizim tamponumuzda tutulur,
 *     alanda her zaman ceviri gorunur.
 *   - Serit: ceviri yalnizca seritte gosterilir; "Ekle" ile yazilanin yerine konur.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package helium314.keyboard.latin.ceviri;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import helium314.keyboard.latin.LatinIME;
import helium314.keyboard.latin.R;
import helium314.keyboard.latin.common.ColorType;
import helium314.keyboard.latin.settings.Settings;

public final class CeviriSeridi extends LinearLayout {

    public static final String ETIKET = "obrix_ceviri_seridi";

    private static final String TERCIHLER = "obrix_ceviri";
    private static final String ANAHTAR_AKTIF = "aktif";
    private static final String ANAHTAR_CANLI = "canli";
    private static final String ANAHTAR_KAYNAK = "kaynak_dil";
    private static final String ANAHTAR_HEDEF = "hedef_dil";
    private static final String ANAHTAR_LIBRE_URL = "libre_url";
    private static final String ANAHTAR_LIBRE_ANAHTAR = "libre_anahtar";

    /** Diller: {kod, gorunen ad}. */
    public static final String[][] DILLER = {
            {"en", "İngilizce"},
            {"tr", "Türkçe"},
            {"de", "Almanca"},
            {"fr", "Fransızca"},
            {"es", "İspanyolca"},
            {"it", "İtalyanca"},
            {"pt", "Portekizce"},
            {"ru", "Rusça"},
            {"ar", "Arapça"},
            {"fa", "Farsça"},
            {"az", "Azerice"},
            {"nl", "Felemenkçe"},
            {"pl", "Lehçe"},
            {"uk", "Ukraynaca"},
            {"el", "Yunanca"},
            {"bg", "Bulgarca"},
            {"ur", "Urduca"},
            {"hi", "Hintçe"},
            {"ja", "Japonca"},
            {"ko", "Korece"},
            {"zh-CN", "Çince (basitleştirilmiş)"},
            {"zh-TW", "Çince (geleneksel)"},
            {"id", "Endonezce"},
            {"sv", "İsveççe"},
            {"ro", "Romence"},
            {"cs", "Çekçe"},
            {"hu", "Macarca"},
            {"sr", "Sırpça"},
            {"he", "İbranice"},
    };

    private static final int AZAMI_SERIT = 280;    // serit kipinde tek istek
    private static final int AZAMI_CANLI = 420;    // canli kipte kaynak tamponu siniri
    private static final int AZAMI_ALAN = 1600;    // alandan okunacak en fazla karakter
    private static final int YOKLAMA_MS = 300;
    private static final int BEKLEME_MS = 420;

    private final LatinIME mIme;
    private final Handler mIsleyici = new Handler(Looper.getMainLooper());
    private final SharedPreferences mTercihler;

    private final TextView mKaynak;
    private final TextView mOk;
    private final TextView mHedef;
    private final TextView mCikti;
    private final TextView mEkle;
    private final TextView mCanliDugme;
    private final TextView mKapat;

    private boolean mAktif;
    private boolean mCanli;
    private String mKaynakDil;   // "auto" veya dil kodu
    private String mHedefDil;
    private String mAlgilanan;

    // serit kipi
    private String mSonCevrilen;
    private String mSonCeviri;

    // canli kip
    private boolean mOturum;
    private String mTaban;        // oturum baslarken alanda duran satir
    private String mYazilan;      // kullanicinin yazdigi kaynak metin
    private String mGosterilen;   // su an alanda duran ceviri
    private String mIstekGovde;   // istek aninda alandaki govde

    private int mIstekNo;
    private boolean mBekliyor;

    private final Runnable mYoklama = new Runnable() {
        @Override
        public void run() {
            if (mAktif) {
                try {
                    kontrolEt();
                } catch (Exception ignored) {
                    // klavye kapanirken olusan yaris durumlari
                }
            }
            mIsleyici.postDelayed(this, YOKLAMA_MS);
        }
    };

    /** Serit kipinde ceviri istegi. */
    private final Runnable mSeritGorevi = new Runnable() {
        @Override
        public void run() {
            final String kaynak = mSonCevrilen;
            if (!mAktif || mCanli || kaynak == null || kaynak.isEmpty()) {
                return;
            }
            istekGonder(kaynak, false);
        }
    };

    /** Canli kipte ceviri istegi. */
    private final Runnable mCanliGorevi = new Runnable() {
        @Override
        public void run() {
            final String kaynak = mYazilan;
            if (!mAktif || !mCanli || kaynak == null || kaynak.isEmpty()) {
                return;
            }
            istekGonder(kaynak, true);
        }
    };

    /** Etkin serit: yeni bir metin alani acildiginda oturumu sifirlamak icin. */
    private static CeviriSeridi sEtkin;

    /** Yeni alan acildiginda cagrilir; canli ceviri oturumunu temizler. */
    public static void oturumuSifirla() {
        final CeviriSeridi serit = sEtkin;
        if (serit != null) {
            serit.sifirla();
        }
    }

    private CeviriSeridi(final LatinIME ime) {
        super(ime);
        sEtkin = this;
        mIme = ime;
        mTercihler = ime.getSharedPreferences(TERCIHLER, Context.MODE_PRIVATE);
        mAktif = mTercihler.getBoolean(ANAHTAR_AKTIF, false);
        mCanli = mTercihler.getBoolean(ANAHTAR_CANLI, true);
        mKaynakDil = mTercihler.getString(ANAHTAR_KAYNAK, "auto");
        mHedefDil = mTercihler.getString(ANAHTAR_HEDEF, "en");

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(3), dp(2), dp(3), dp(2));
        setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mKaynak = rozet();
        mKaynak.setOnClickListener(v -> {
            if (!mAktif) {
                ac();
                return;
            }
            dilSeciciGoster(true);
        });

        mOk = yazi(11f, false);
        mOk.setText("→");
        mOk.setPadding(dp(2), 0, dp(2), 0);

        mHedef = rozet();
        mHedef.setOnClickListener(v -> {
            if (!mAktif) {
                ac();
                return;
            }
            dilSeciciGoster(false);
        });

        mCikti = yazi(13f, false);
        mCikti.setMaxLines(2);
        mCikti.setEllipsize(TextUtils.TruncateAt.END);
        mCikti.setPadding(dp(6), dp(3), dp(4), dp(3));
        mCikti.setOnClickListener(v -> {
            if (!mAktif) {
                ac();
            } else {
                ceviriyiKopyala();
            }
        });
        mCikti.setOnLongClickListener(v -> {
            ceviriyiKopyala();
            return true;
        });

        mEkle = yazi(12f, true);
        mEkle.setText("Ekle");
        mEkle.setPadding(dp(6), dp(4), dp(6), dp(4));
        mEkle.setOnClickListener(v -> ceviriyiYaz());

        mCanliDugme = yazi(13f, true);
        mCanliDugme.setText("⇄");
        mCanliDugme.setPadding(dp(7), dp(3), dp(7), dp(3));
        mCanliDugme.setOnClickListener(v -> {
            mCanli = !mCanli;
            mTercihler.edit().putBoolean(ANAHTAR_CANLI, mCanli).apply();
            sifirla();
            if (!mAktif) {
                ac();
            }
            gorunumuGuncelle();
            Toast.makeText(mIme, mCanli ? "Canlı çeviri açık" : "Canlı çeviri kapalı",
                    Toast.LENGTH_SHORT).show();
        });

        mKapat = yazi(14f, true);
        mKapat.setText("✕");
        mKapat.setPadding(dp(6), dp(3), dp(6), dp(3));
        mKapat.setOnClickListener(v -> {
            mAktif = false;
            mTercihler.edit().putBoolean(ANAHTAR_AKTIF, false).apply();
            sifirla();
            gorunumuGuncelle();
        });

        addView(mKaynak);
        addView(mOk);
        addView(mHedef);
        addView(mCikti, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addView(mEkle);
        addView(mCanliDugme);
        addView(mKapat);

        renkleriUygula();
        gorunumuGuncelle();
    }

    // ------------------------------------------------------------- kurulum

    /** Seridi IME giris gorunumune yerlestirir; ikinci kez eklemez. */
    public static void kur(final LatinIME ime, final View girisGorunumu) {
        if (ime == null || girisGorunumu == null) {
            return;
        }
        if (girisGorunumu.findViewWithTag(ETIKET) != null) {
            return;
        }
        final View cerceve = girisGorunumu.findViewById(R.id.main_keyboard_frame);
        if (!(cerceve instanceof LinearLayout)) {
            return;
        }
        final LinearLayout cerceveDuzeni = (LinearLayout) cerceve;
        final CeviriSeridi serit = new CeviriSeridi(ime);
        serit.setTag(ETIKET);
        // 0 = oneriler seridi, 1 = klavye alani -> araya girer
        final int konum = Math.min(1, cerceveDuzeni.getChildCount());
        cerceveDuzeni.addView(serit, konum, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // -------------------------------------------------------------- gorunum

    private TextView yazi(final float boyut, final boolean kalin) {
        final TextView tv = new TextView(mIme);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, boyut);
        if (kalin) {
            tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
        }
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private TextView rozet() {
        final TextView tv = yazi(11f, true);
        tv.setPadding(dp(6), dp(4), dp(6), dp(4));
        return tv;
    }

    private int renk(final ColorType tur, final int varsayilan) {
        try {
            if (Settings.getValues() == null) {
                return varsayilan;
            }
            return Settings.getValues().mColors.get(tur);
        } catch (Throwable t) {
            return varsayilan;
        }
    }

    private void renkleriUygula() {
        final GradientDrawable arka = new GradientDrawable();
        arka.setColor(renk(ColorType.STRIP_BACKGROUND, 0xFF202124));
        arka.setCornerRadius(dp(8));
        setBackground(arka);

        final int metin = renk(ColorType.SUGGESTED_WORD, 0xFFEEEEEE);
        final int dugme = renk(ColorType.FUNCTIONAL_KEY_TEXT, 0xFF8AB4F8);
        mKaynak.setTextColor(dugme);
        mHedef.setTextColor(dugme);
        mOk.setTextColor(metin);
        mEkle.setTextColor(dugme);
        mKapat.setTextColor(dugme);
        mCikti.setTextColor(metin);
    }

    private void gorunumuGuncelle() {
        final String kaynakKisa;
        if ("auto".equals(mKaynakDil)) {
            kaynakKisa = mAlgilanan == null ? "AUTO" : mAlgilanan.toUpperCase(Locale.ROOT);
        } else {
            kaynakKisa = mKaynakDil.toUpperCase(Locale.ROOT);
        }
        mKaynak.setText(kaynakKisa);
        mHedef.setText(mHedefDil.toUpperCase(Locale.ROOT));
        mCanliDugme.setTextColor(mCanli
                ? renk(ColorType.SUGGESTION_AUTO_CORRECT, 0xFF66BB6A)
                : renk(ColorType.FUNCTIONAL_KEY_TEXT, 0xFF8AB4F8));
        mCanliDugme.setAlpha(mCanli ? 1f : 0.45f);
        mKapat.setVisibility(mAktif ? VISIBLE : GONE);
        mKaynak.setAlpha(mAktif ? 1f : 0.55f);
        mHedef.setAlpha(mAktif ? 1f : 0.55f);

        if (!mAktif) {
            mCikti.setText("🌐 Çeviri kapalı — açmak için dokunun");
            mEkle.setVisibility(GONE);
            return;
        }
        if (mBekliyor && mSonCeviri == null) {
            mCikti.setText("çevriliyor…");
            mEkle.setVisibility(GONE);
            return;
        }
        if (mSonCeviri != null) {
            mCikti.setText(mSonCeviri);
            mEkle.setVisibility(!mCanli && mSonCevrilen != null ? VISIBLE : GONE);
        } else {
            mCikti.setText(mCanli ? "yazmaya başlayın (canlı)" : "yazmaya başlayın");
            mEkle.setVisibility(GONE);
        }
    }

    private void ac() {
        mAktif = true;
        mTercihler.edit().putBoolean(ANAHTAR_AKTIF, true).apply();
        sifirla();
        gorunumuGuncelle();
        mIsleyici.removeCallbacks(mYoklama);
        mIsleyici.postDelayed(mYoklama, YOKLAMA_MS);
        kontrolEt();
    }

    private void sifirla() {
        mIsleyici.removeCallbacks(mSeritGorevi);
        mIsleyici.removeCallbacks(mCanliGorevi);
        mIstekNo++;
        mBekliyor = false;
        mSonCeviri = null;
        mSonCevrilen = null;
        mAlgilanan = null;
        mOturum = false;
        mTaban = null;
        mYazilan = "";
        mGosterilen = "";
        mIstekGovde = null;
    }

    // ------------------------------------------------------- metin gozetimi

    private void kontrolEt() {
        if (!mAktif || !mIme.isInputViewShown()) {
            return;
        }
        final InputConnection baglanti = mIme.getCurrentInputConnection();
        if (baglanti == null) {
            return;
        }
        final EditorInfo bilgi = mIme.getCurrentInputEditorInfo();
        if (gizliAlan(bilgi)) {
            mCikti.setText("şifre/gizli alanda çeviri yapılmaz");
            mEkle.setVisibility(GONE);
            sifirla();
            return;
        }
        final String satir = satirOku(baglanti);
        if (mCanli) {
            canliKontrol(baglanti, satir);
        } else {
            seritKontrol(satir);
        }
    }

    private static String satirOku(final InputConnection baglanti) {
        final CharSequence once = baglanti.getTextBeforeCursor(AZAMI_ALAN, 0);
        final String metin = once == null ? "" : once.toString();
        final int satirSonu = metin.lastIndexOf('\n');
        return satirSonu >= 0 ? metin.substring(satirSonu + 1) : metin;
    }

    // ---------------------------------------------------------- serit kipi

    private void seritKontrol(final String satir) {
        final String parca = satir.trim();
        if (parca.equals(mSonCevrilen)) {
            return;
        }
        mSonCevrilen = parca;
        mIsleyici.removeCallbacks(mSeritGorevi);
        mIstekNo++;
        if (!uygunMu(parca)) {
            mSonCeviri = null;
            mBekliyor = false;
            gorunumuGuncelle();
            return;
        }
        mSonCeviri = null;
        mBekliyor = true;
        gorunumuGuncelle();
        mIsleyici.postDelayed(mSeritGorevi, BEKLEME_MS);
    }

    // ----------------------------------------------------------- canli kip

    private void canliKontrol(final InputConnection baglanti, final String satir) {
        if (!mOturum) {
            oturumBaslat(satir);
            return;
        }
        if (mTaban == null || !satir.startsWith(mTaban)) {
            oturumBaslat(satir);
            return;
        }
        final String govde = satir.substring(mTaban.length());
        final String yeniKaynak;
        if (govde.startsWith(mGosterilen)) {
            yeniKaynak = mYazilan + govde.substring(mGosterilen.length());
        } else if (mGosterilen.startsWith(govde)) {
            // kullanici sildi: ceviri metninden silinen kadar kaynaktan da sil
            final int silinen = mGosterilen.length() - govde.length();
            final int kaynakUzunluk = mYazilan.length();
            yeniKaynak = mYazilan.substring(0,
                    Math.max(0, kaynakUzunluk - Math.min(silinen, kaynakUzunluk)));
        } else {
            oturumBaslat(satir);
            return;
        }
        if (yeniKaynak.length() > AZAMI_CANLI) {
            mOturum = false;
            mBekliyor = false;
            mSonCeviri = null;
            mCikti.setText("satır çok uzun — canlı çeviri bu satırda durdu");
            mEkle.setVisibility(GONE);
            return;
        }
        if (yeniKaynak.equals(mYazilan)) {
            return;
        }
        mYazilan = yeniKaynak;
        mIsleyici.removeCallbacks(mCanliGorevi);
        mIstekNo++;
        if (yeniKaynak.trim().isEmpty()) {
            mBekliyor = false;
            mSonCeviri = null;
            gorunumuGuncelle();
            return;
        }
        mBekliyor = true;
        gorunumuGuncelle();
        mIsleyici.postDelayed(mCanliGorevi, BEKLEME_MS);
    }

    private void oturumBaslat(final String satir) {
        mOturum = true;
        mTaban = satir;
        mYazilan = "";
        mGosterilen = "";
        mIstekGovde = null;
        mIsleyici.removeCallbacks(mCanliGorevi);
        mIstekNo++;
        mBekliyor = false;
        mSonCeviri = null;
        gorunumuGuncelle();
    }

    // ------------------------------------------------------------- istekler

    private void istekGonder(final String kaynak, final boolean canli) {
        mBekliyor = true;
        final String govde = canli ? govdeOku() : null;
        if (canli) {
            mIstekGovde = govde;
        }
        gorunumuGuncelle();
        final int istek = ++mIstekNo;
        CeviriMotoru.cevir(kaynak, mKaynakDil, mHedefDil,
                mTercihler.getString(ANAHTAR_LIBRE_URL, ""),
                mTercihler.getString(ANAHTAR_LIBRE_ANAHTAR, ""),
                new CeviriMotoru.Sonuc() {
                    @Override
                    public void basarili(final String ceviri, final String algilananDil) {
                        if (istek != mIstekNo) {
                            return;
                        }
                        mBekliyor = false;
                        mSonCeviri = ceviri;
                        mAlgilanan = algilananDil;
                        if (canli) {
                            canliUygula(ceviri, govde);
                        }
                        gorunumuGuncelle();
                    }

                    @Override
                    public void hata(final String mesaj) {
                        if (istek != mIstekNo) {
                            return;
                        }
                        mBekliyor = false;
                        mSonCeviri = null;
                        mCikti.setText("çeviri alınamadı: " + mesaj);
                        mEkle.setVisibility(GONE);
                    }
                });
    }

    private String govdeOku() {
        final InputConnection baglanti = mIme.getCurrentInputConnection();
        if (baglanti == null || mTaban == null) {
            return null;
        }
        final String satir = satirOku(baglanti);
        return satir.startsWith(mTaban) ? satir.substring(mTaban.length()) : null;
    }

    private void canliUygula(final String ceviri, final String istekGovde) {
        if (!mCanli || istekGovde == null) {
            return;
        }
        final InputConnection baglanti = mIme.getCurrentInputConnection();
        if (baglanti == null) {
            return;
        }
        final String satir = satirOku(baglanti);
        if (mTaban == null || !satir.startsWith(mTaban)) {
            oturumBaslat(satir);
            return;
        }
        final String govde = satir.substring(mTaban.length());
        if (!govde.equals(istekGovde)) {
            // kullanici bu arada yazmaya devam etti; yeni istek zaten yolda
            return;
        }
        if (!govde.startsWith(mGosterilen) && !mGosterilen.startsWith(govde)) {
            oturumBaslat(satir);
            return;
        }
        if (ceviri.trim().isEmpty()) {
            // motor bos dondurduyse metni silmeyelim
            mGosterilen = govde;
            return;
        }
        if (!ceviri.equals(govde)) {
            mIme.ceviriIleDegistir(govde, ceviri);
        }
        mGosterilen = ceviri;
    }

    // ---------------------------------------------------------- yardimcilar

    private static boolean uygunMu(final String metin) {
        if (metin.length() < 2) {
            return false;
        }
        for (int i = 0; i < metin.length(); i++) {
            if (Character.isLetter(metin.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean gizliAlan(final EditorInfo bilgi) {
        if (bilgi == null) {
            return false;
        }
        final int tur = bilgi.inputType & InputType.TYPE_MASK_CLASS;
        final int degisken = bilgi.inputType & InputType.TYPE_MASK_VARIATION;
        if (tur == InputType.TYPE_CLASS_TEXT) {
            return degisken == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || degisken == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || degisken == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        return tur == InputType.TYPE_CLASS_NUMBER
                && degisken == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    }

    // ------------------------------------------------------------- eylemler

    private void ceviriyiYaz() {
        final String kaynak = mSonCevrilen;
        final String ceviri = mSonCeviri;
        if (kaynak == null || ceviri == null) {
            return;
        }
        final InputConnection baglanti = mIme.getCurrentInputConnection();
        if (baglanti == null) {
            return;
        }
        final CharSequence once = baglanti.getTextBeforeCursor(kaynak.length() + 32, 0);
        final String simdiki = once == null ? "" : once.toString();
        final int kaldirilacak = ortakSon(simdiki, kaynak);
        mIme.ceviriIleDegistir(simdiki.substring(simdiki.length() - kaldirilacak), ceviri);
        mSonCeviri = null;
        mSonCevrilen = null;
        mCikti.setText("eklendi");
        mEkle.setVisibility(GONE);
    }

    private static int ortakSon(final String a, final String b) {
        int n = 0;
        final int azami = Math.min(a.length(), b.length());
        while (n < azami && a.charAt(a.length() - 1 - n) == b.charAt(b.length() - 1 - n)) {
            n++;
        }
        return n;
    }

    private void ceviriyiKopyala() {
        if (mSonCeviri == null) {
            return;
        }
        try {
            final ClipboardManager pano = (ClipboardManager)
                    mIme.getSystemService(Context.CLIPBOARD_SERVICE);
            if (pano != null) {
                pano.setPrimaryClip(ClipData.newPlainText("ceviri", mSonCeviri));
                Toast.makeText(mIme, "Çeviri kopyalandı", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------- dil secici

    private void dilSeciciGoster(final boolean kaynakIcin) {
        try {
            final ScrollView kaydirma = new ScrollView(mIme);
            kaydirma.setBackground(arka());
            final LinearLayout liste = new LinearLayout(mIme);
            liste.setOrientation(VERTICAL);
            kaydirma.addView(liste);
            final PopupWindow pencere = new PopupWindow(kaydirma, dp(250), dp(320), true);
            pencere.setOutsideTouchable(true);

            if (kaynakIcin) {
                liste.addView(dilSatiri("Otomatik algıla", "auto", true, pencere));
            }
            for (final String[] dil : DILLER) {
                liste.addView(dilSatiri(dil[1] + "  (" + dil[0] + ")", dil[0],
                        !kaynakIcin, pencere));
            }
            pencere.showAsDropDown(this);
        } catch (Throwable t) {
            Toast.makeText(mIme, "Dil seçici açılamadı: " + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private TextView dilSatiri(final String metin, final String kod, final boolean hedefIcin,
                               final PopupWindow pencere) {
        final TextView satir = new TextView(mIme);
        final boolean secili = hedefIcin ? kod.equals(mHedefDil) : kod.equals(mKaynakDil);
        satir.setText(secili ? "✓  " + metin : "     " + metin);
        satir.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        satir.setTextColor(renk(ColorType.SUGGESTED_WORD, 0xFFEEEEEE));
        satir.setPadding(dp(10), dp(10), dp(10), dp(10));
        satir.setOnClickListener(v -> {
            if (hedefIcin) {
                mHedefDil = kod;
                mTercihler.edit().putString(ANAHTAR_HEDEF, kod).apply();
            } else {
                mKaynakDil = kod;
                mTercihler.edit().putString(ANAHTAR_KAYNAK, kod).apply();
            }
            pencere.dismiss();
            sifirla();
            gorunumuGuncelle();
            kontrolEt();
        });
        return satir;
    }

    private GradientDrawable arka() {
        final GradientDrawable arka = new GradientDrawable();
        arka.setColor(renk(ColorType.KEY_BACKGROUND, 0xFF2D2F31));
        arka.setCornerRadius(dp(10));
        return arka;
    }

    private int dp(final float deger) {
        return Math.round(deger * getResources().getDisplayMetrics().density);
    }

    // --------------------------------------------------------- yasam dongusu

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        renkleriUygula();
        gorunumuGuncelle();
        mIsleyici.removeCallbacks(mYoklama);
        if (mAktif) {
            mIsleyici.postDelayed(mYoklama, YOKLAMA_MS);
        }
    }

    @Override
    protected void onSizeChanged(final int w, final int h, final int eskiW, final int eskiH) {
        super.onSizeChanged(w, h, eskiW, eskiH);
        if (h != eskiH) {
            // IME'nin dokunulabilir bolgesi serit yuksekligine bagli; degisince yeniden hesaplansin
            post(() -> {
                final View kok = getRootView();
                if (kok != null) {
                    kok.requestApplyInsets();
                }
            });
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        mIsleyici.removeCallbacks(mYoklama);
        mIsleyici.removeCallbacks(mSeritGorevi);
        mIsleyici.removeCallbacks(mCanliGorevi);
        mIstekNo++;
        super.onDetachedFromWindow();
    }
}
