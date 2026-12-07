# Obrix Çeviri Klavye

Yazdığınız metni **klavyeden çıkmadan** başka bir dile çeviren, **çeviriyi tamamen cihaz üzerinde yapan** açık kaynak Android klavyesi.

Bu proje, çok iyi çalışan ve aktif olarak geliştirilen açık kaynak klavye **[HeliBoard](https://github.com/HeliBorg/HeliBoard)** (GPLv3, OpenBoard'un bakımlı devamı) üzerine kurulmuştur. HeliBoard'un tüm klavye yetenekleri (otomatik düzeltme, kaydırmalı yazma, çoklu dil, sözlükler, temalar, tek elle mod, pano geçmişi, emoji arama, araç çubuğu…) aynen durur; üzerine **cihaz üstü çeviri şeridi** eklenmiştir.

> Bu depo, HeliBoard'un bir çatalıdır (fork). Çeviriyle ilgili kod `app/src/main/java/helium314/keyboard/latin/ceviri/` altındadır.

---

## Nasıl çalışır

1. Yazarsınız.
2. Klavyenin üstündeki şeritte o satırın çevirisi görünür.
3. **Ekle** düğmesine basarsınız: yazdığınız metin silinir, yerine çevirisi yazılır.

Canlı/otomatik değiştirme **yoktur** — neyin çevrileceğine siz karar verirsiniz.

## Özellikler

- **Cihaz üstü çeviri (offline):** Google ML Kit kullanılır. Çeviri telefonunuzda yapılır; **yazdığınız metin hiçbir sunucuya gönderilmez.**
- **Kaynak dil seçimi:** `AUTO` (cihaz üstü dil tanıma) veya 50+ dil arasından elle seçim.
- **Hedef dil seçimi:** 50+ dil; liste cihazın desteklediği dillerden otomatik oluşturulur.
- **Tek dokunuşla yerleştir:** `Ekle` yazdığınızı silip yerine çevirisini koyar.
- **Kopyala:** çeviriye dokunmak panoya kopyalar.
- **Şifre/gizli alanlarda çeviri kapalıdır.**
- Çeviri dışındaki her şey (yazma, sözlük, düzeltme) tamamen **çevrimdışı** çalışır.

### Dil modelleri hakkında
ML Kit çeviri, dil çifti başına yaklaşık **30 MB**'lık bir model kullanır. Model **ilk kullanımda bir kez** Google sunucularından indirilir ve cihazda saklanır; indirildikten sonra çeviri için **internet gerekmez**. Şerit, model indirilirken "dil modeli hazırlanıyor…" gösterir.

## Kurulum

1. [Releases](../../releases) bölümünden en son APK'yı indirin ve kurun.
2. Ayarlar → Sistem → Diller ve giriş → **Klavyeler** → *Obrix Çeviri Klavye*'yi açın.
3. Herhangi bir metin alanında klavyeyi seçin.
4. Klavyenin üstündeki ince şeritte **🌐 Çeviri kapalı** yazısına dokunun.
5. `TR → EN` rozetleriyle kaynak/hedef dili ayarlayın (`AUTO` = otomatik algıla).
6. Yazın; şeritte çeviriyi görün, `Ekle` ile yerine koyun. `✕` çeviriyi kapatır.

## Gizlilik

- Çeviri **cihaz üzerinde** yapılır; metniniz çeviri için hiçbir sunucuya gönderilmez.
- Tek ağ trafiği, dil modelinin ilk indirilmesidir (Google ML Kit model sunucuları).
- Uygulamada reklam, izleme veya bağış/destek bağlantısı yoktur.
- `android.permission.INTERNET` yalnızca model indirme içindir.

## Derleme

```bash
./gradlew assembleRelease
# çıktı: app/build/outputs/apk/release/ObrixCeviriKlavye_<sürüm>-release.apk
```

Gerekenler: JDK 21, Android SDK (compileSdk 37), NDK 28. Her `main` push'unda GitHub Actions APK'yı derleyip Release olarak yayınlar (`.github/workflows/apk.yml`).

> **İmza anahtarı:** Proje herkese açık olduğu için imza anahtarı (`keys/obrix-ceviri.p12`, şifre `ceviri2026`, alias `ceviri`) depoda durur; böylece sürümler birbirinin üzerine kurulabilir. Kendi dağıtımınızı yapacaksanız bu anahtarı değiştirin.

## Bilinen sınırlar

- Cihaz üstü modeller çevrimiçi Google Çeviri kadar akıcı değildir; kısa/cümle parçası metinlerde sonuçlar daha birebir olur.
- `AUTO` dil tanıma çok kısa metinlerde yanılabilir; emin değilseniz kaynak dili elle seçin.
- Tam ekran (çıkarılmış) metin modunda ve donanım klavyesi kullanılırken şerit görünmez.
- Her dil çifti için model indirildiğinden çok sayıda dil kullanmak depolama tüketir.

## Lisans ve atıf

- Bu çatal: **GPL-3.0-only**.
- Taban: **HeliBoard** — Copyright HeliBoard katkıcıları ve The Android Open Source Project (dosyalarda ayrı ayrı belirtilmiştir), `LICENSE`, `LICENSE-Apache-2.0`, `LICENSE-CC-BY-SA-4.0` dosyaları korunmuştur.
- Çeviri: Google ML Kit (cihaz üstü).
- Uygulama adı, simgesi, paket adı (`dev.obrix.ceviri`) ve imza anahtarı bu çatala aittir; HeliBoard projesinin resmî sürümü değildir.
