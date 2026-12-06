/*
 * CeviriSeridi — klavyenin ustunde duran, yazarken ceviri yapan serit.
 *
 * Mantik: yazilan metin (imlec oncesi) 350 ms'de bir yoklanir, metin degistiyse
 * 450 ms beklenip ceviri istenir. Sonuc seritte gosterilir; "Ekle" ile yazilan
 * metnin yerine cevirisi konur.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package helium314.keyboard.latin.ceviri;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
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

    private static final String ETIKET = "obrix_ceviri_seridi";
    private static final String TERCIHLER = "obrix_ceviri";
    private static final String ANAHTAR_AKTIF = "aktif";
    private static final String ANAHTAR_HEDEF = "hedef_dil";
    private static final String ANAHTAR_LIBRE_URL = "libre_url";
    private static final String ANAHTAR_LIBRE_ANAHTAR = "libre_anahtar";

    /** Hedef dil listesi: {kod, gorunen ad}. */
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
            {"id", "Endonezce"},
            {"sv", "İsveççe"},
            {"ro", "Romence"},
            {"cs", "Çekçe"},
    };

    private static final int AZAMI_KAYNAK = 280;   // tek istekte cevrilecek en fazla karakter
    private static final int YOKLAMA_MS = 350;     // metin degisti mi kontrol araligi
    private static final int BEKLEME_MS = 450;     // yazmayi biraktiktan sonra ceviriye kadar

    private final LatinIME mIme;
    private final Handler mIsleyici = new Handler(Looper.getMainLooper());
    private final SharedPreferences mTercihler;

    private final TextView mDil;
    private final TextView mCikti;
    private final TextView mEkle;
    private final TextView mKapat;

    private boolean mAktif;
    private String mHedef;             // hedef dil kodu
    private String mAlgilanan;         // motorun bildirdigi kaynak dil
    private String mSonKaynak;         // cevrilen (veya cevrilmekte olan) metin
    private String mSonCeviri;         // gosterilen ceviri
    private int mIstekNo;              // eski yanitlari elemek icin
    private boolean mBekliyor;

    private final Runnable mYoklama = new Runnable() {
        @Override
        public void run() {
            if (!mAktif) {
                return;
            }
            try {
                metniKontrolEt();
            } catch (Exception ignored) {
                // klavye kapanirken olusan yaris durumlari
            }
            mIsleyici.postDelayed(this, YOKLAMA_MS);
        }
    };

    private final Runnable mCeviriGorevi = new Runnable() {
        @Override
        public void run() {
            final String kaynak = mSonKaynak;
            if (!mAktif || kaynak == null || kaynak.isEmpty()) {
                return;
            }
            mBekliyor = true;
            gorunumuGuncelle();
            final int istek = ++mIstekNo;
            CeviriMotoru.cevir(kaynak, mHedef,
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
    };

    private CeviriSeridi(final LatinIME ime) {
        super(ime);
        mIme = ime;
        mTercihler = ime.getSharedPreferences(TERCIHLER, Context.MODE_PRIVATE);
        mAktif = mTercihler.getBoolean(ANAHTAR_AKTIF, false);
        mHedef = mTercihler.getString(ANAHTAR_HEDEF, "en");

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(4), dp(2), dp(4), dp(2));
        setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mDil = yazi(12f, true);
        mDil.setPadding(dp(8), dp(4), dp(8), dp(4));
        mDil.setOnClickListener(v -> dileDokunuldu());

        mCikti = yazi(13f, false);
        mCikti.setSingleLine(false);
        mCikti.setMaxLines(2);
        mCikti.setEllipsize(TextUtils.TruncateAt.END);
        mCikti.setPadding(dp(8), dp(4), dp(4), dp(4));
        mCikti.setOnClickListener(v -> ceviriyiKopyala());
        mCikti.setOnLongClickListener(v -> {
            ceviriyiKopyala();
            return true;
        });

        mEkle = yazi(12f, true);
        mEkle.setText("Ekle");
        mEkle.setPadding(dp(8), dp(4), dp(8), dp(4));
        mEkle.setOnClickListener(v -> ceviriyiYaz());

        mKapat = yazi(14f, true);
        mKapat.setText("✕");
        mKapat.setPadding(dp(8), dp(4), dp(8), dp(4));
        mKapat.setOnClickListener(v -> {
            mAktif = false;
            mTercihler.edit().putBoolean(ANAHTAR_AKTIF, false).apply();
            mIsleyici.removeCallbacks(mCeviriGorevi);
            mSonCeviri = null;
            mSonKaynak = null;
            gorunumuGuncelle();
        });

        addView(mDil);
        addView(mCikti, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addView(mEkle);
        addView(mKapat);

        renkleriUygula();
        gorunumuGuncelle();
    }

    // ------------------------------------------------------------- kurulum

    /**
     * Seridi verilen IME giris gorunumune yerlestirir. Birden cok cagrilirsa
     * ikinci kez eklemez.
     */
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
        // 0 = oneriler seridi, 1 = klavye alani -> araya girer, klavyeyi asagi itmez
        final int konum = Math.min(1, cerceveDuzeni.getChildCount());
        cerceveDuzeni.addView(serit, konum, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // -------------------------------------------------------------- gorunum

    private TextView yazi(final float boyut, final boolean kalin) {
        final TextView tv = new TextView(mIme);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, boyut);
        if (kalin) {
            tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        }
        tv.setIncludeFontPadding(false);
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
        mDil.setTextColor(dugme);
        mEkle.setTextColor(dugme);
        mKapat.setTextColor(dugme);
        mCikti.setTextColor(metin);
    }

    private void gorunumuGuncelle() {
        if (!mAktif) {
            mDil.setText("🌐 Çeviri kapalı");
            mCikti.setText("Yazarken çevirmek için dokunun");
            mEkle.setVisibility(GONE);
            mKapat.setVisibility(GONE);
            return;
        }
        final String kaynak = mAlgilanan == null ? "oto" : mAlgilanan.toUpperCase(Locale.ROOT);
        mDil.setText(kaynak + " → " + mHedef.toUpperCase(Locale.ROOT));
        if (mSonCeviri != null) {
            mCikti.setText(mSonCeviri);
            mEkle.setVisibility(VISIBLE);
        } else if (mBekliyor) {
            mCikti.setText("çevriliyor…");
            mEkle.setVisibility(GONE);
        } else {
            mCikti.setText("yazmaya başlayın");
            mEkle.setVisibility(GONE);
        }
        mKapat.setVisibility(VISIBLE);
    }

    private void dileDokunuldu() {
        if (!mAktif) {
            mAktif = true;
            mTercihler.edit().putBoolean(ANAHTAR_AKTIF, true).apply();
            mSonKaynak = null;
            mSonCeviri = null;
            gorunumuGuncelle();
            mIsleyici.removeCallbacks(mYoklama);
            mIsleyici.postDelayed(mYoklama, YOKLAMA_MS);
            metniKontrolEt();
            return;
        }
        dilSeciciGoster();
    }

    // ------------------------------------------------------- metin gozetimi

    private void metniKontrolEt() {
        if (!mIme.isInputViewShown()) {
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
            mSonKaynak = null;
            return;
        }
        final CharSequence once = baglanti.getTextBeforeCursor(AZAMI_KAYNAK * 3, 0);
        final String metin = once == null ? "" : once.toString();
        final String parca = sonParca(metin);
        if (parca.equals(mSonKaynak)) {
            return;
        }
        mSonKaynak = parca;
        mIsleyici.removeCallbacks(mCeviriGorevi);
        if (!uygunMu(parca)) {
            mSonCeviri = null;
            mBekliyor = false;
            mIstekNo++;
            gorunumuGuncelle();
            return;
        }
        mSonCeviri = null;
        mBekliyor = true;
        gorunumuGuncelle();
        mIsleyici.postDelayed(mCeviriGorevi, BEKLEME_MS);
    }

    /** Imlec oncesi metnin ceviriye uygun son parcasini (satir) dondurur. */
    private static String sonParca(final String metin) {
        int bas = 0;
        final int satir = metin.lastIndexOf('\n');
        if (satir >= 0 && satir + 1 < metin.length()) {
            bas = satir + 1;
        }
        String parca = metin.substring(bas);
        if (parca.length() > AZAMI_KAYNAK) {
            parca = parca.substring(parca.length() - AZAMI_KAYNAK);
            final int bosluk = parca.indexOf(' ');
            if (bosluk > 0 && bosluk < 40) {
                parca = parca.substring(bosluk + 1);
            }
        }
        return parca.trim();
    }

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
        return tur == InputType.TYPE_CLASS_NUMBER && degisken == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    }

    // ------------------------------------------------------------- eylemler

    private void ceviriyiYaz() {
        final String kaynak = mSonKaynak;
        final String ceviri = mSonCeviri;
        if (kaynak == null || ceviri == null) {
            return;
        }
        final InputConnection baglanti = mIme.getCurrentInputConnection();
        if (baglanti == null) {
            return;
        }
        baglanti.beginBatchEdit();
        try {
            baglanti.finishComposingText();
            final CharSequence once = baglanti.getTextBeforeCursor(kaynak.length() + 32, 0);
            final String simdiki = once == null ? "" : once.toString();
            final int kaldirilacak = ortakSon(simdiki, kaynak);
            if (kaldirilacak > 0) {
                baglanti.deleteSurroundingText(kaldirilacak, 0);
            }
            baglanti.commitText(ceviri, 1);
        } finally {
            baglanti.endBatchEdit();
        }
        mSonCeviri = null;
        mSonKaynak = null;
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

    private void dilSeciciGoster() {
        try {
            final ScrollView kaydirma = new ScrollView(mIme);
            kaydirma.setBackground(arka());
            final LinearLayout liste = new LinearLayout(mIme);
            liste.setOrientation(VERTICAL);
            kaydirma.addView(liste);
            final PopupWindow pencere = new PopupWindow(kaydirma, dp(230), dp(300), true);
            pencere.setOutsideTouchable(true);
            for (final String[] dil : DILLER) {
                final TextView satir = new TextView(mIme);
                satir.setText(dil[1] + "  (" + dil[0] + ")");
                satir.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                satir.setTextColor(renk(ColorType.SUGGESTED_WORD, 0xFFEEEEEE));
                satir.setPadding(dp(12), dp(10), dp(12), dp(10));
                satir.setOnClickListener(v -> {
                    mHedef = dil[0];
                    mTercihler.edit().putString(ANAHTAR_HEDEF, mHedef).apply();
                    pencere.dismiss();
                    mAlgilanan = null;
                    mSonCeviri = null;
                    mSonKaynak = null;
                    gorunumuGuncelle();
                    metniKontrolEt();
                });
                liste.addView(satir);
            }
            pencere.showAsDropDown(this);
        } catch (Throwable t) {
            Toast.makeText(mIme, "Dil seçici açılamadı: " + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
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
    protected void onDetachedFromWindow() {
        mIsleyici.removeCallbacks(mYoklama);
        mIsleyici.removeCallbacks(mCeviriGorevi);
        mIstekNo++;
        super.onDetachedFromWindow();
    }
}
