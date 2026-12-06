# Obrix Çeviri Klavye

Yazdığınız metni **klavyeden çıkmadan, yazarken canlı olarak** başka bir dile çeviren açık kaynak Android klavyesi.

Bu proje, çok iyi çalışan ve aktif olarak geliştirilen açık kaynak klavye **[HeliBoard](https://github.com/HeliBorg/HeliBoard)** (GPLv3, OpenBoard'un bakımlı devamı) üzerine kurulmuştur. HeliBoard'un tüm klavye yetenekleri (otomatik düzeltme, kaydırmalı yazma, çoklu dil, sözlükler, temalar, tek elle mod, pano geçmişi, emoji arama, araç çubuğu…) aynen durur; üzerine **canlı çeviri şeridi** eklenmiştir.

> Bu depo, HeliBoard'un bir çatalıdır (fork). Değişiklikler `app/src/main/java/helium314/keyboard/latin/ceviri/` altında ve `LatinIME.setInputView()` içindeki tek satırlık bağlantıdadır.

---

## Özellikler

- **Yazarken çeviri:** İmleç önündeki satır 350 ms'de bir yoklanır; yazmayı ~0,5 sn bıraktığınızda çeviri istenir ve şeritte gösterilir.
- **Tek dokunuşla yerleştir:** `Ekle` düğmesi yazdığınız metni silip yerine çevirisini koyar (kelime ortasında, cümle ortasında, imleç nerede olursa olsun).
- **Kaynak dil otomatik algılanır**, hedef dili siz seçersiniz (25 dil).
- **Şifre/gizli alanlarda çeviri kapalıdır** — metin hiçbir yere gönderilmez.
- **İki motor:**
  - `Google gtx` (varsayılan, API anahtarı gerekmez, dili otomatik algılar)
  - `LibreTranslate` (kendi sunucunuzu kullanmak isterseniz)
- **Çevrimdışı değildir**, ağ gerekir. Klavyenin geri kalanı (yazma, sözlük, düzeltme) tamamen çevrimdışı çalışır.
- Klavye temasıyla uyumlu, 1–2 satır yüksekliğinde ince bir şerit; kapalıyken tek bir "🌐 Çeviri kapalı" düğmesi kadar yer kaplar.

## Nasıl kullanılır

1. [Releases](../../releases) bölümünden en son APK'yı indirin ve kurun.
2. Ayarlar → Sistem → Diller ve giriş → **Klavyeler** → *Obrix Çeviri Klavye*'yi açın.
3. Herhangi bir metin alanında klavyeyi seçin.
4. Klavyenin üstündeki ince şeritte **🌐 Çeviri kapalı** yazısına dokunun → canlı çeviri başlar.
5. `TR → EN` etiketine dokunarak hedef dili seçin.
6. Yazın; şeritte çeviriyi görün. `Ekle` ile yazdığınızın yerine çevirisini koyun, çeviri metnine dokunarak panoya kopyalayın, `✕` ile canlı çeviriyi kapatın.

## Gizlilik

Çeviri şeridi açıkken **yalnızca imleç önündeki metin parçası** (en fazla 280 karakter, o anki satır) seçtiğiniz çeviri servisine gönderilir. Varsayılan motor Google'ın anahtarsız `translate_a/single` ucu, alternatif LibreTranslate'tir. Metin yalnızca siz çeviriyi açtığınızda gönderilir; kapalıyken hiçbir veri çıkmaz. Şifre alanlarında şerit otomatik olarak devre dışı kalır.

Ağ erişimi (`android.permission.INTERNET`) yalnızca bu özellik için eklendi.

## Derleme

```bash
./gradlew assembleRelease
# çıktı: app/build/outputs/apk/release/ObrixCeviriKlavye_1.0.0-release.apk
```

Gerekenler: JDK 21, Android SDK (compileSdk 37), NDK 28. Her `main` push'unda GitHub Actions APK'yı derleyip Release olarak yayınlar (`.github/workflows/apk.yml`).

> **İmza anahtarı:** Proje herkese açık olduğu için imza anahtarı (`keys/obrix-ceviri.p12`, şifre `ceviri2026`, alias `ceviri`) depoda durur; böylece sürümler birbirinin üzerine kurulabilir. Kendi dağıtımınızı yapacaksanız bu anahtarı değiştirin.

## Bilinen sınırlar

- Çeviri çevrimiçidir; uçucu bağlantıda gecikme olabilir.
- Tam ekran (çıkarılmış) metin modunda ve donanım klavyesi kullanılırken şerit görünmez.
- Çok uzun paragraflar 280 karakterlik son parça hâlinde çevrilir.
- Google'ın anahtarsız ucu resmî olmayan bir uçtur; yoğun kullanımda sınırlayabilir. Bu durumda LibreTranslate sunucu adresi girilebilir.

## Lisans ve atıf

- Bu çatal: **GPL-3.0-only**.
- Taban: **HeliBoard** — Copyright HeliBoard katkıcıları ve The Android Open Source Project (dosyalarda ayrı ayrı belirtilmiştir), `LICENSE`, `LICENSE-Apache-2.0`, `LICENSE-CC-BY-SA-4.0` dosyaları korunmuştur.
- Uygulama adı, paket adı (`dev.obrix.ceviri`) ve imza anahtarı bu çatala aittir; HeliBoard projesinin resmî sürümü değildir.
