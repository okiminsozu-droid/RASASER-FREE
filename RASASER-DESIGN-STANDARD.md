# RaSaSeR — Ortak Görsel Tasarım Standardı
Durum: zorunlu, 12 Aralık 2026. Kapsam: bütün RaSaSeR uygulamaları ve sonraki güncellemeler.

1. İşlevleri, verileri, izinleri, paket kimliğini ve çalışan altyapıyı görsel yenileme sırasında değiştirme. Çalışan sürümü geri dönüş için koru.
2. Ana kontrollerde emoji, karakter, eski stil çizgi ikon ve düz tarih geçmiş görünümler yerine gerçek nesneden esinlenen güncel, premium, katmanlı 3D ikonlar kullan. Kamera, mikrofon, radyo, TV, telefon, navigasyon ve ayarlar kolay ayırt edilsin. Üçüncü taraf uygulamalarda mümkünse gerçek yüklü uygulama ikonunu kullan.
3. Kart, tema, düğme ve ikonlar bütünsel görünmeli: saten metal, cam veya mat yüzey, kontrollü gölge, doğal ışık, yumuşak köşe, yüksek kontrast; gereksiz neon, parlama ve karmaşa yok. Renk tema değişse de tutarlı olmalı.
4. Vektör veya yoğunluğa uygun yüksek çözünürlüklü yerel varlıklar; çevrimdışı çalışmalı. Ağdan font/ikon indirmeyi zorunlu kılma. Önbellekli çizim, ölçüye duyarlı geometri; gereksiz sürekli animasyon yok.
5. Araçta dokunma hedeflerini ideal olarak 48 dp veya daha büyük tut, küçük ekran ve yatay ekranlarda okunabilirliği doğrula. Gerçek veri yoksa boş durum göster; temsili telemetriyi canlı diye sunma. Güvenlik sınırlamalarını koru.
6. Her görsel değişiklikte önce tasarım, sonra mevcut eylem eşleştirmesi, ardından CI derleme ve imza doğrulaması, en son gerçek cihazda görsel ve işlevsel test. Derleme başarılı olması cihaz testinin yapıldığı anlamına gelmez.
7. Yeni uygulamalar başlangıçtan bu standardı kullanır. Mevcut uygulamalara aşamalı ve geriye uyumlu uygula; izinsiz toplu kaynak değişikliği yapma.
