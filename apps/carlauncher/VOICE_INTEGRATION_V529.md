# RaSaSeR CAR LAUNCHER – V5.2.9 Premium
## Entegrasyon kaydı (20.12.2026)

Temel: V5.2.8, 0bea34542f074bf3f9491e568a4a0a92b72dd2c9. Önceki kaynak paketi ve premium dashboard yerleşimi korunmuştur. Test APK ayrı applicationIdSuffix kullanır.

Gönderilen KOMUTLAR.zip yalnızca KOMUTLAR.md içerir; README.md'de sözü edilen Kotlin sınıfları ZIP'te yoktur. Bu nedenle uygulamanın mevcut Kotlin motorları ile uyumlu, eklemeli entegrasyon yapılmıştır.

### Komutlar
- RaSaSeR / Hey RaSaSeR öneki; virgül, sonra ve ardından ile sıralı en çok altı komut.
- Müziği aç, sonraki/önceki şarkı, duraklat, devam et, KRAL FM aç, canlı TV aç, sesi aç/kıs.
- Haritayı aç, Kadıköy'e git, Atatürk Havalimanı için rota çiz, eve git, işe rota çiz.
- Ev/iş adresi ve AI ayarları: Ayarlar → AI · Ev / iş ve uyarılar. Adresleri kullanıcı kendisi kaydeder, sadece cihazda tercih olarak saklanır; istenen rota açıldığında harita uygulamasına iletilir.
- Hızım kaç, hız sınırı ne, yol bilgisi ver, özet geç, önümde kavşak var mı, ışık var mı, gişe var mı, tünel var mı.
- Sesli uyarıları aç/kapat, hız sınırı uyarısını aç/kapat, kavşak uyarıları aç/kapat, karayolu uyarıları aç/kapat, trafik uyarıları aç/kapat. Ses ayarı ekran kartlarını veya hız hesaplarını kapatmaz.
- Uygulamaları aç, araç bilgisini aç, telefonu aç, CarPlay'i aç, Android Auto'yu aç, bağımsız Android'i aç.

### Yol güvenliği
Mevcut OpenStreetMap sorgusu, bağlı yol düğümleri üzerindeki traffic_signals, crossing, motorway_junction ve toll_booth etiketlerini de alır. Tünel girişleri, bağlanan yol segmentlerinin tunnel=yes etiketinden belirlenir. Yol topolojisi ile kavşaklar belirlenir; sıradan kavşak tehlikeli kavşak diye adlandırılmaz. Yön, tazelik, yola eşleme ve tekrar engelleme kontrolü korunur. Mevcut 500 m olay uyarıları korunur; yeni sıradan kavşak, trafik ışığı ve geçit uyarıları 300 m içinde değerlendirilir.

### Sınırlar
Canlı trafik yoğunluğu için doğrulanmış bir veri sağlayıcısı mevcut değildir. Asistan verinin bulunmadığını açıkça söyler, yoğunluk uydurmaz. Trafik tercihi ileride gerçek sağlayıcı eklenirse kullanılabilir. Radar konumlarını sorgulama/duyurma V5.2.8'deki gibi devre dışıdır. Mikrofon gizlice ya da sürekli arka planda dinlemez; mevcut kullanıcı başlatmalı komut yöntemi korunmuştur. CarPlay ve Android Auto alıcıları önceki bağlanma mekanizmasını kullanır; alıcı uygulamasının bulunması fiziksel bağlantının başarıyla gerçekleştiği anlamına gelmez. Yol etiketleri eksik/eski olabilir; trafik levhaları esastır. Fiziksel araçta saha testi gereklidir.
