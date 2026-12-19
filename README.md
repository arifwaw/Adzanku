# Adzanku

Aplikasi jadwal adzan Android: lokasi GPS, 5 suara adzan berbeda, pengingat waktu hampir habis.

## Membuat APK (tanpa Android Studio)
1. Buat repository baru di GitHub, lalu unggah seluruh isi folder ini (termasuk folder .github).
2. Buka tab Actions > "Build APK" > Run workflow (atau otomatis saat push).
3. Tunggu sekitar 5 menit, buka run yang selesai, unduh artifact "Adzanku-apk" (berisi app-debug.apk).
4. Pindahkan ke HP, buka, izinkan "Pasang dari sumber ini".

Alternatif: buka folder ini di Android Studio, pilih Build > Build APK(s).

## Suara adzan
Lima suara bawaan (res/raw/adzan_*.wav) hanyalah nada contoh yang berbeda tiap waktu.
Untuk suara adzan asli: di aplikasi, tekan "Ganti suara" pada tiap waktu sholat dan pilih file mp3 dari HP,
atau ganti file di app/src/main/res/raw/ dengan nama yang sama.

## Izin saat pertama dibuka
Lokasi, notifikasi, dan alarm tepat waktu. Di beberapa HP (Xiaomi, Oppo, Vivo, Samsung) matikan
penghemat baterai untuk Adzanku agar alarm tidak tertunda.
