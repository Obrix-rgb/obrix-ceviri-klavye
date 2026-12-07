/*
 * CeviriSeridi — klavyenin ustunde duran ceviri seridi.
 *
 * Kullanim: yazarsiniz, seritte ceviri gorunur, "Ekle" ile yazdiginizin
 * yerine ceviri konur. Ceviri cihaz ustunde (ML Kit) yapilir; yalnizca
 * dil modeli ilk kullanimda bir kez indirilir.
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

import java.util.List;
import java.util.Locale;

import helium314.keyboard.latin.LatinIME;
import helium314.keyboard.latin.R;
import helium314.keyboard.latin.common.ColorType;
import helium314.keyboard.latin.settings.Settings;

public final class CeviriSeridi extends LinearLayout {

    public static final String ETIKET = "obrix_ceviri_seridi";

    private static final String TERCIHLER = "obrix_ceviri";
    private static final String ANAHTAR_AKTIF = "aktif";
    private static final String ANAHTAR_KAYNAK = "kaynak_dil";
    private static final String ANAHTAR_HEDEF = "hedef_dil";

    private static final int AZAMI_KARAKTER = 420;
    private static final int YOKLAMA_MS = 300;
    private static final int BEKLEME_MS = 450;

    private final LatinIME mIme;
    private final Handler mIsleyici = new Handler(Looper.getMainLooper());
    private final SharedPreferences mTercihler;

    private final TextView mKaynak;
    private final TextView mOk;
    private final TextView mHedef;
    private final TextView mCikti;
    private final TextView mEkle;
    private final TextView mKapat;

    private boolean mAktif;
    private String mKaynakDil;
    private String mHedefDil;
    private String mAlgilanan;

    private String mSonCevrilen;
    private String mSonCeviri;
    private String mDurum;
    private int mIstekNo;
    private boolean mBekliyor;

    /** Etkin serit: yeni bir metin alani acildiginda durumu temizlemek icin. */
    private static CeviriSeridi sEtkin;

    public static void oturumuSifirla() {
        final CeviriSeridi serit = sEtkin;
        if (serit != null) {
            serit.sifirla();
        }
    }

    private final Runnable mYoklama = new Runnable() {
        @Override
        public void run() {
            if (mAktif) {
                try {
                    kontrolEt();
                } catch (Exception ignored) {
                }
            }
            mIsleyici.postDelayed(this, YOKLAMA_MS);
        }
    };

    private final Runnable mCeviriGorevi = new Runnable() {
        @Override
        public void run() {
            final String kaynak = mSonCevrilen;
            if (!mAktif || kaynak == null || kaynak.isEmpty()) {
                return;
            }
            istekGonder(kaynak);
        }
    };

    private CeviriSeridi(final LatinIME ime) {
        super(ime);
        sEtkin = this;
        mIme = ime;
        mTercihler = ime.getSharedPreferences(TERCIHLER, Context.MODE_PRIVATE);
        mAktif = mTercihler.getBoolean(ANAHTAR_AKTIF, false);
        // Varsayilan kaynak dil Turkce: cihaz ustu dil tanima (AUTO) istege bagli.
        // Boylece dil tanima herhangi bir nedenle calismasa bile ceviri calisir.
        if (!mTercihler.getBoolean("kaynak_goc", false)) {
            if ("auto".equals(mTercihler.getString(ANAHTAR_KAYNAK, "auto"))) {
                mTercihler.edit().putString(ANAHTAR_KAYNAK, "tr").apply();
            }
            mTercihler.edit().putBoolean("kaynak_goc", true).apply();
        }
        mKaynakDil = mTercihler.getString(ANAHTAR_KAYNAK, "tr");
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
            } else {
                dilSeciciGoster(true);
            }
        });

        mOk = yazi(11f, false);
        mOk.setText("→");
        mOk.setPadding(dp(2), 0, dp(2), 0);

        mHedef = rozet();
        mHedef.setOnClickListener(v -> {
            if (!mAktif) {
                ac();
            } else {
                dilSeciciGoster(false);
            }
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
        mEkle.setPadding(dp(7), dp(4), dp(7), dp(4));
        mEkle.setOnClickListener(v -> ceviriyiYaz());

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
        addView(mKapat);

        renkleriUygula();
        gorunumuGuncelle();
    }

    // ------------------------------------------------------------- kurulum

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
        mKaynak.setText(kaynakEtiketi());
        mHedef.setText(mHedefDil.toUpperCase(Locale.ROOT));
        mKapat.setVisibility(mAktif ? VISIBLE : GONE);
        mKaynak.setAlpha(mAktif ? 1f : 0.55f);
        mHedef.setAlpha(mAktif ? 1f : 0.55f);

        if (!mAktif) {
            mCikti.setText("🌐 Çeviri kapalı — açmak için dokunun");
            mEkle.setVisibility(GONE);
            return;
        }
        if (mDurum != null) {
            mCikti.setText(mDurum);
            mEkle.setVisibility(GONE);
            return;
        }
        if (mSonCeviri != null) {
            mCikti.setText(mSonCeviri);
            mEkle.setVisibility(mSonCevrilen != null ? VISIBLE : GONE);
            return;
        }
        mCikti.setText("yazmaya başlayın");
        mEkle.setVisibility(GONE);
    }

    private String kaynakEtiketi() {
        if (!"auto".equals(mKaynakDil)) {
            return mKaynakDil.toUpperCase(Locale.ROOT);
        }
        return mAlgilanan == null ? "AUTO" : mAlgilanan.toUpperCase(Locale.ROOT);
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
        mIsleyici.removeCallbacks(mCeviriGorevi);
        mIstekNo++;
        mBekliyor = false;
        mSonCeviri = null;
        mSonCevrilen = null;
        mDurum = null;
        mAlgilanan = null;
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
            if (mSonCevrilen != null) {
                sifirla();
            }
            return;
        }
        final String satir = satirOku(baglanti).trim();
        if (satir.equals(mSonCevrilen)) {
            return;
        }
        mSonCevrilen = satir;
        mIsleyici.removeCallbacks(mCeviriGorevi);
        mIstekNo++;
        if (!uygunMu(satir)) {
            mSonCeviri = null;
            mDurum = null;
            mBekliyor = false;
            gorunumuGuncelle();
            return;
        }
        mSonCeviri = null;
        mDurum = null;
        mBekliyor = true;
        gorunumuGuncelle();
        mIsleyici.postDelayed(mCeviriGorevi, BEKLEME_MS);
    }

    private static String satirOku(final InputConnection baglanti) {
        final CharSequence once = baglanti.getTextBeforeCursor(AZAMI_KARAKTER * 4, 0);
        final String metin = once == null ? "" : once.toString();
        final int satirSonu = metin.lastIndexOf('\n');
        String satir = satirSonu >= 0 ? metin.substring(satirSonu + 1) : metin;
        if (satir.length() > AZAMI_KARAKTER) {
            satir = satir.substring(satir.length() - AZAMI_KARAKTER);
            final int bosluk = satir.indexOf(' ');
            if (bosluk > 0 && bosluk < 40) {
                satir = satir.substring(bosluk + 1);
            }
        }
        return satir;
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
        return tur == InputType.TYPE_CLASS_NUMBER
                && degisken == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    }

    // ------------------------------------------------------------- istekler

    private void istekGonder(final String kaynak) {
        mBekliyor = true;
        final int istek = ++mIstekNo;
        try {
            CeviriMotoru.cevir(kaynak, mKaynakDil, mHedefDil, new CeviriMotoru.Sonuc() {
                @Override
                public void durum(final String mesaj) {
                    if (istek != mIstekNo) {
                        return;
                    }
                    mDurum = mesaj;
                    gorunumuGuncelle();
                }

                @Override
                public void basarili(final String ceviri, final String algilananDil) {
                    if (istek != mIstekNo) {
                        return;
                    }
                    mBekliyor = false;
                    mDurum = null;
                    mSonCeviri = ceviri;
                    if (algilananDil != null) {
                        mAlgilanan = algilananDil;
                    }
                    gorunumuGuncelle();
                }

                @Override
                public void hata(final String mesaj) {
                    if (istek != mIstekNo) {
                        return;
                    }
                    mBekliyor = false;
                    mDurum = null;
                    mSonCeviri = null;
                    mCikti.setText("çeviri alınamadı: " + mesaj);
                    mEkle.setVisibility(GONE);
                }
            });
        } catch (Throwable t) {
            // ceviri altyapisi yuklenemese bile klavye cokmesin
            mBekliyor = false;
            mDurum = null;
            mSonCeviri = null;
            mCikti.setText("çeviri başlatılamadı: " + t);
            mEkle.setVisibility(GONE);
        }
    }

    // ------------------------------------------------------------- eylemler

    private void ceviriyiYaz() {
        final String kaynak = mSonCevrilen;
        final String ceviri = mSonCeviri;
        if (kaynak == null || ceviri == null || ceviri.isEmpty()) {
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
        mDurum = null;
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
            final PopupWindow pencere = new PopupWindow(kaydirma, dp(260), dp(340), true);
            pencere.setOutsideTouchable(true);

            if (kaynakIcin) {
                liste.addView(dilSatiri("Otomatik algıla", "auto", false, pencere));
            }
            for (final String[] dil : CeviriMotoru.diller()) {
                if (!kaynakIcin && dil[0].equals(mKaynakDil)) {
                    continue; // kaynak ile hedef ayni olmasin
                }
                liste.addView(dilSatiri(dil[1], dil[0], true, pencere));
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
        mIsleyici.removeCallbacks(mCeviriGorevi);
        mIstekNo++;
        super.onDetachedFromWindow();
    }
}
