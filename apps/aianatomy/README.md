# AIANATOMY STUDIO — Android FREE v1.09

Bağımsız public Android istemcisi, ayrı paket: `com.rasaser.free.aianatomy`. Android 8+ (API 26), hedef Android 15 (API 35). Önceki özel uygulamaya veya diğer RaSaSeR uygulamalarına müdahale etmez. Debug test APK'sı; yayın imzası ve Google Play yayını değildir.

## v1.09 değişikliği
Sabit sahne fikirleri menüsü kaldırıldı. Serbest sahne promptu alanı ve aynı metni düzenleyen geniş editör eklendi; yazılan/yapıştırılan metin mevcut taslak ve üretim isteğiyle aynıdır. Panodan yalnızca yazılı metin alınır, mevcut seçimi değiştirir veya imleç konumuna ekler. Metin sessizce kesilmez.

## Kullanım
- **Stüdyo:** Serbest sahne promptu (yazma, panodan yapıştırma, geniş editör, karakter sayacı), 15/30/60/120 sn, 1080p/2K/4K hedefi, dikey 9:16 / 24 FPS. Ayrı anlatım metni (yazma/yapıştırma) ve Türkçe veya İngilizce anlatım (uyumlu sunucuda ses + altyazı), fizik yönlendirmesi, referans sürekliliği ve GPU çözünürlük artırma seçenekleri. Anlatımlı üretim süresi ses uzunluğuna bağlıdır. Yerel taslak ve çekim kontrol listesi bağlantısız çalışır.
- **Projeler:** Uyumlu sunucudan kuyruk, sahne ilerlemesi, sonuç durumu, teknik kalite raporu, UUID ile yeniden açma, kesintiden devam. Doğrulanmış sonuçta çıktı adı ve kullanıcı tarafından ayarlanmış özel arşiv bağlantısı. Proje veya sunucu silme yoktur.
- **Ayarlar:** Kullanıcının yetkili HTTPS sunucu adresi ve yalnız oturumda tutulan istemci erişim anahtarı. Anahtar girilmeden bulut işi başlatılmaz. Çıkışta oturum anahtarı silinir; otomatik yedekleme kapalıdır. Özel arşiv adresi isteğe bağlıdır.

**Sınırlar:** APK görüntü/ses sentez modelini içermez, çevrimdışı video üretmez, GPU tahsis etmez, ücretsiz sınırsız render garantisi vermez. Uyumlu ve yetkili üretim sunucusu gerekir. Hedef çözünürlük yerel model ve ölçekleme desteğine bağlıdır; 4K yerel üretim doğrulanmış değildir. Çevresel ses yükleme veya yatay format mevcut protokolde yoktur. İstemci sadece fonksiyonel API talebi/izlemesi yapar; gerçek motor ve özel dosyalar public depoya alınmamıştır. Teknik rapor tek başına insan anatomisi/fizik doğruluğunu kanıtlamaz.

## Derleme
Gradle 8.9, AGP 8.7.3, JDK 17, Android SDK 35. `gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`.

GitHub Actions **AIANATOMY Studio FREE Debug APK** yalnız bu klasör değişince standart public Linux runner üzerinde tetiklenir. Önce depo güvenlik/metadata kontrolü, sonra derleme, birim testleri, lint, APK imza ve manifest doğrulaması, SHA-256 ve kısa süreli test artifact. Ücretli runner, özel repo klonlama, servis anahtarı veya release imzalama kullanılmaz. Test artefaktı public koddan üretildiği için herkese açık olabilir.

## Basit sunucu sözleşmesi
Kullanıcının sağladığı HTTPS kökü, Bearer istemci anahtarı, `GET /health`, `GET /jobs`, `GET /jobs/{uuid}`, `GET /monitor`, `POST /jobs`, `POST /jobs/{uuid}/resume?confirm_stopped=true` JSON arayüzleri. POST tekrarları için `Idempotency-Key`. Sonuçların doğrulaması sunucuya aittir; bu public istemcide sunucu implementasyonu, motor, kullanıcı verisi veya kimlik bilgisi yoktur.
