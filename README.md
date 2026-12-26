# Fit3 Companion

Navigasi dengan peta rute ala Garmin di **Samsung Galaxy Fit3**. HP yang menghitung (GPS, rute, proyeksi peta), jam yang menggambar. Peta tetap jalan **walau layar HP mati**, karena tidak ada screen sharing: HP hanya mengirim garis rute dan teks, sekitar 1 KB setiap 2 detik.

- Banner atas: panah belokan berikutnya, jarak, dan nama jalan
- Peta heading-up: rute di depan (biru), yang sudah dilewati (abu-abu), titik belokan (putih), tujuan (merah), posisi kamu (chevron kuning)
- Bawah: perkiraan jam tiba dan sisa jarak
- Getar 150 m sebelum belok, dan saat tiba

> **Tidak resmi dan eksperimental.** Tidak berafiliasi dengan Samsung atau Google. Butuh firmware jam yang dimodifikasi lewat [fit3-toolkit](https://github.com/yksen/fit3-toolkit). Flash firmware bisa membuat jam tidak bisa dipakai: baca dokumentasi fit3-toolkit dan simpan firmware stock-nya.

## Yang dibutuhkan

- Galaxy Fit3 (SM-R390) dengan firmware **R390XXU0AZA3** dan **Application Hub** dari [fit3-toolkit](https://github.com/yksen/fit3-toolkit), dengan patch Bluetooth (bawaan paket default fit3-toolkit)
- HP Android 8 atau lebih baru, dengan jam sudah di-pair
- Internet di HP (untuk rute dan pencarian tempat)

## Pasang

Unduh dari tab **Actions**, pilih build terakhir yang hijau, lalu bagian **Artifacts**:

- `companion-f3x`: app jam. Pasang lewat tab *Apps* di app fit3-toolkit, atau dari PC:
  `python -I src/device/f3x_install.py --addr <alamat-jam> install companion.f3x`
- `fit3-companion-apk`: app Android. APK ini ditandatangani dengan debug key publik (`android/debug.keystore`), jadi versi baru bisa langsung dipasang di atas versi lama.

## Pakai

1. Di jam, buka **Application Hub → Companion**.
2. Di HP, buka **Fit3 Companion**, lalu cari tujuan, atau dari Google Maps pilih tempat → **Bagikan** → Fit3 Companion.
3. Tekan **Mulai navigasi**. HP boleh dikantongi dengan layar mati.

**Kirim tes ke jam** mengirim satu layar contoh, untuk mengecek koneksi. **Simulasi perjalanan** menjalankan rute di 12 m/s tanpa GPS, untuk mencoba di meja.

## Cara kerja

```
HP (Android)                                              Jam (Application Hub)
GPS ─┐                                                    companion.f3x
     ├─ cocokkan ke rute ─ susun layar ─ Bluetooth ─────▶ baca /user/cnsc0.dat | cnsc1.dat
OSRM ┘  (OpenStreetMap)    (SceneBuilder)  (RFCOMM ch.29)  gambar kotak, garis, teks (LVGL)
```

App jam hanya menggambar **scene**: daftar kotak, polyline, dan label dalam piksel layar (256 × 402). Formatnya ada di [`watch/cn_scene.h`](watch/cn_scene.h). Dua file dipakai bergantian dengan nomor urut dan CRC-32, jadi file yang setengah tertulis tidak pernah ditampilkan. File ditulis lewat layanan file Bluetooth jam (protokol di [docs/protocol.md fit3-toolkit](https://github.com/yksen/fit3-toolkit/blob/master/docs/protocol.md)).

Rute diambil dari server publik [OSRM](https://project-osrm.org/) (profil mobil, data © kontributor OpenStreetMap), dan pencarian tempat dari [Nominatim](https://nominatim.org/). Garis rutenya bisa sedikit berbeda dari Google Maps.

## Build sendiri

```sh
# app Android (JDK 17+, Android SDK)
cd android && ./gradlew assembleDebug testDebugUnitTest

# app jam (arm-none-eabi-gcc, Python 3 + numpy + Pillow, clone fit3-toolkit)
python -I <fit3-toolkit>/src/f3x/build_f3x.py watch/companion.c build/companion.f3x --name Companion --icon watch/icon.png
```

Tes tanpa jam:

- `tools/emu_test.py` menjalankan app jam di emulator firmware fit3-toolkit (kode firmware asli R390XXU0AZA3): membuka app dari Hub, memberi scene, lalu mengecek objek LVGL yang dibuat. Butuh `main-hubtest.bin` dari firmware stock milikmu sendiri (cara buat ada di kepala file).
- `tools/render_scene.py` menggambar file scene ke PNG. `SceneTest` di app Android menulis contoh scene ke `android/app/build/scenes/`.
- `tools/probe_line.py` mengecek alamat fungsi `lv_line` di firmware (lihat `watch/cn_lvgl.h`).

## Lisensi dan kredit

Apache-2.0. Dibangun di atas [fit3-toolkit](https://github.com/yksen/fit3-toolkit) (Apache-2.0): format `.f3x`, Application Hub, `ui.h`, emulator, dan protokol file Bluetooth. Alamat fungsi `lv_line` pertama kali terlihat di [FitNav](https://github.com/StevenSteel7/FitNav), lalu dicek ulang di emulator; kode FitNav tidak dipakai. Tidak ada firmware, font, atau gambar milik Samsung di repo ini.
