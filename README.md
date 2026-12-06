# Obrix Çeviri Klavye

Yazdığınız metni **klavyeden çıkmadan, yazarken canlı olarak** başka bir dile çeviren açık kaynak Android klavyesi.

Bu proje, çok iyi çalışan ve aktif olarak geliştirilen açık kaynak klavye **[HeliBoard](https://github.com/HeliBorg/HeliBoard)** (GPLv3, OpenBoard'un bakımlı devamı) üzerine kurulmuştur. HeliBoard'un tüm klavye yetenekleri (otomatik düzeltme, kaydırmalı yazma, çoklu dil, sözlükler, temalar, tek elle mod, pano geçmişi, emoji arama, araç çubuğu…) aynen durur; üzerine **canlı çeviri katmanı** eklenmiştir.

> Bu depo, HeliBoard'un bir çatalıdır (fork). Çeviriyle ilgili kod `app/src/main/java/helium314/keyboard/latin/ceviri/` altındadır.

---

## İki çalışma kipi

| Kip | Davranış |
|---|---|
| **Canlı (⇄ açık, varsayılan)** | Gboard/SwiftKey'in "yazarken çevir"i gibi: yazdığınız metin, siz yazarken alanda hedef dile çevrilerek değiştirilir. |
| **Şerit (⇄ kapalı)** | Çeviri yalnızca klavyenin üstündeki şeritte gösterilir; `Ekle` ile yazdığınızın yerine koyarsınız. |

Şeritteki **⇄** düğmesi iki kip arasında geçiş yapar.

## Özellikler

- **Canlı çeviri:** imleç önündeki metin 300 ms'de bir yoklanır, yazmayı ~0,4 sn bıraktığınızda çeviri yapılır ve alana yazılır. Silme işlemleri de kaynak metne yansıtılır.
- **Kaynak dil seçimi:** `AUTO` rozetine dokunarak kaynak dili elle seçebilirsiniz (30 dil + otomatik algılama).
- **Hedef dil seçimi:** sağdaki dil rozetine dokunarak 30 dil arasından seçin.
- **Tek dokunuşla yerleştir (şerit kipi):** `Ekle` yazdığınızı silip yerine çevirisini koyar; çeviriye dokunmak panoya kopyalar.
- **Şifre/gizli alanlarda çeviri kapalıdır** — metin hiçbir yere gönderilmez.
- **İki motor:** `Google` (varsayılan, API anahtarı gerekmez) ve `LibreTranslate` (kendi sunucunuz).
- Klavye temasıyla uyumlu ince şerit; kapalıyken tek satır.
- Çeviri dışındaki her şey (yazma, sözlük, düzeltme) tamamen **çevrimdışı** çalışır.

## Nasıl kullanılır

1. [Releases](../../releases) bölümünden en son APK'yı indirin ve kurun.
2. Ayarlar → Sistem → Diller ve giriş → **Klavyeler** → *Obrix Çeviri Klavye*'yi açın.
3. Herhangi bir metin alanında klavyeyi seçin.
4. Klavyenin üstündeki ince şeritte **🌐 Çeviri kapalı** yazısına dokunun.
5. `TR → EN` rozetleriyle kaynak/hedef dili ayarlayın (`AUTO` = otomatik algıla).
6. Yazın: canlı kipte alanda çeviriyi görürsünüz; şerit kipinde `Ekle` ile yerleştirirsiniz.
7. `✕` çeviriyi kapatır.

## Gizlilik

Çeviri açıkken **yalnızca o anki satır** (en fazla 420 karakter) seçtiğiniz çeviri servisine gönderilir. Varsayılan motor Google'ın anahtarsız `translate_a/single` ucu, alternatif LibreTranslate'tir. Çeviri kapalıyken hiçbir veri çıkmaz; şifre alanlarında şerit otomatik devre dışı kalır.

Ağ erişimi (`android.permission.INTERNET`) yalnızca bu özellik için eklendi. Uygulamada bağış/destek bağlantısı, reklam veya izleme yoktur.

## Derleme

```bash
./gradlew assembleRelease
# çıktı: app/build/outputs/apk/release/ObrixCeviriKlavye_<sürüm>-release.apk
```

Gerekenler: JDK 21, Android SDK (compileSdk 37), NDK 28. Her `main` push'unda GitHub Actions APK'yı derleyip Release olarak yayınlar (`.github/workflows/apk.yml`).

> **İmza anahtarı:** Proje herkese açık olduğu için imza anahtarı (`keys/obrix-ceviri.p12`, şifre `ceviri2026`, alias `ceviri`) depoda durur; böylece sürümler birbirinin üzerine kurulabilir. Kendi dağıtımınızı yapacaksanız bu anahtarı değiştirin.

## Bilinen sınırlar

- Çeviri çevrimiçidir; uçucu bağlantıda gecikme olabilir.
- Canlı kipte silme işlemi, çeviri metninden silinen karakter sayısı kadar kaynak metinden de siler (oransal bir eşleme değil); çok kısa kelimelerde bu bazen tuhaf ara sonuçlar üretebilir.
- Canlı kip 420 karakteri aşan satırlarda o satır için durur (sonsuz istek döngüsünü önlemek için).
- Tam ekran (çıkarılmış) metin modunda ve donanım klavyesi kullanılırken şerit görünmez.
- Google'ın anahtarsız ucu resmî olmayan bir uçtur; yoğun kullanımda sınırlayabilir. Bu durumda LibreTranslate sunucu adresi girilebilir.
- Otomatik büyük harf/otomatik düzeltme, çevrilmiş metin üzerinde çalışır; bu yüzden canlı kipte agresif otomatik düzeltmeyi kapatmak isteyebilirsiniz.

## Lisans ve atıf

- Bu çatal: **GPL-3.0-only**.
- Taban: **HeliBoard** — Copyright HeliBoard katkıcıları ve The Android Open Source Project (dosyalarda ayrı ayrı belirtilmiştir), `LICENSE`, `LICENSE-Apache-2.0`, `LICENSE-CC-BY-SA-4.0` dosyaları korunmuştur.
- Uygulama adı, simgesi, paket adı (`dev.obrix.ceviri`) ve imza anahtarı bu çatala aittir; HeliBoard projesinin resmî sürümü değildir.
