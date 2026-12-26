<p align="center">
  <img src="docs/images/banner.png" alt="Fit3 Companion: navigasi peta rute di Galaxy Fit3" width="100%">
</p>

<p align="center">
  <b>HP yang menghitung, jam yang menggambar.</b><br>
  Peta rute heading-up, panah belokan, dan getar di pergelangan tangan, tanpa screen sharing,<br>
  jadi <b>tetap jalan walau layar HP mati</b> di kantong.
</p>

<p align="center">
  <a href="https://github.com/thekill022/fit3-companion/releases/latest"><b>Unduh</b></a> ·
  <a href="#pasang">Pasang</a> ·
  <a href="#pakai">Pakai</a> ·
  <a href="#cara-kerja">Cara kerja</a> ·
  <a href="#build-sendiri">Build sendiri</a> ·
  <a href="README.md">English</a>
</p>

---

<p align="center">
  <img src="docs/images/screens.png" alt="Tampilan di jam" width="100%">
</p>

## Fitur

| | |
|---|---|
| 🧭 **Mode Google Maps** | Bagikan tempat dari Google Maps, tekan **Mulai di Google Maps**: Google yang menavigasi, jam menampilkan panah, jarak, nama jalan, dan ringkasan perjalanannya di peta rute. Arahan dan status tiba dari Google, sama persis dengan di HP. |
| 🗺️ **Peta heading-up** | Rute di depan (biru), yang sudah dilewati (abu-abu), belokan berikutnya (putih), tujuan (merah), posisimu (chevron kuning). Zoom otomatis mendekati belokan. |
| ↪️ **Panah dan jarak** | Banner berisi panah belokan, jarak, dan nama jalan berikutnya. |
| 📳 **Getar** | 150 m sebelum belok, dan saat tiba. |
| 🔋 **Ringan** | Sekitar 1 KB setiap 2 detik lewat Bluetooth; layar HP boleh mati. |
| 🔎 **Pencarian tahan typo** | Dua mesin pencari OpenStreetMap sekaligus ([Photon](https://photon.komoot.io) + [Nominatim](https://nominatim.org)), tempat terdekat duluan, seluruh dunia. Bisa juga tempel koordinat atau link. |
| 📍 **Bagikan dari Google Maps** | Buka tempat → **Bagikan → Fit3 Companion**. Tujuan terakhir tinggal sekali ketuk. |
| 🌐 **Indonesia dan Inggris** | Mengikuti bahasa HP, di HP maupun di jam. |
| 🧪 **Bisa dites di meja** | Tombol layar tes, dan simulasi perjalanan tanpa GPS. |

> **Tidak resmi dan eksperimental.** Tidak berafiliasi dengan Samsung atau Google. Butuh firmware jam yang dimodifikasi lewat [fit3-toolkit](https://github.com/yksen/fit3-toolkit). Flash firmware bisa membuat jam tidak bisa dipakai: baca dokumentasi fit3-toolkit dan simpan firmware stock-nya. Tetap lihat jalan, bukan jam.

## Yang dibutuhkan

- Galaxy Fit3 (SM-R390) dengan firmware **R390XXU0AZA3**, **Application Hub** dari fit3-toolkit, dan patch Bluetooth-nya (keduanya ada di paket default fit3-toolkit)
- HP Android 8 atau lebih baru, sudah di-pair dengan jam
- Internet di HP (untuk rute dan pencarian)

## Pasang

<p>
  <a href="https://github.com/thekill022/fit3-companion/releases/latest/download/fit3-companion.apk"><img alt="Unduh APK" src="https://img.shields.io/badge/Unduh-APK-3ddc84?style=for-the-badge&logo=android&logoColor=white"></a>
  <a href="https://github.com/thekill022/fit3-companion/releases/latest/download/companion.f3x"><img alt="Unduh app jam" src="https://img.shields.io/badge/Unduh-app%20jam%20(.f3x)-1fa092?style=for-the-badge"></a>
</p>

Dari [Release](https://github.com/thekill022/fit3-companion/releases/latest) terbaru:

- `fit3-companion.apk`: app Android. Buka di HP untuk memasang (izinkan pemasangan dari browser atau file manager). Ditandatangani dengan debug key publik, jadi versi baru bisa dipasang di atas versi lama.
- `companion.f3x`: app jam. Pasang lewat tab *Apps* di app Android fit3-toolkit, atau dari PC:
  `python -I src/device/f3x_install.py --addr <alamat-jam> install companion.f3x`

Di HP, atur **Pengaturan → Aplikasi → Fit3 Companion → Baterai → Tidak dibatasi**, supaya Android tidak menghentikannya di kantong.

## Pakai

Dua mode, dipilih di bagian atas app:

- **Google Maps:** izinkan *Akses notifikasi* sekali (kalau Android bilang dibatasi: Info aplikasi → ⋮ → *Izinkan setelan terbatas*), lalu di Google Maps buka tempatnya → **Bagikan → Fit3 Companion** dan tekan **Mulai di Google Maps**. Notifikasi Google Maps harus menyala.
- **Rute sendiri** (OpenStreetMap, menggambar garis rute di jam):

1. Di jam, buka **Application Hub → Companion**.
2. Di HP, buka **Fit3 Companion** lalu cari tempat, atau dari Google Maps buka tempat → **Bagikan** → Fit3 Companion.
3. Tekan **Mulai navigasi**, lalu kantongi HP.

**Kirim layar tes ke jam** mengecek koneksi dengan satu layar contoh. **Simulasi perjalanan** menjalankan rute di 12 m/s tanpa GPS.

## Cara kerja

```
HP (Android)                                                Jam (Application Hub)
GPS ──┐                                                     companion.f3x
      ├─ cocokkan rute ─ susun layar ─ Bluetooth ─────────▶ baca /user/cnsc0.dat | cnsc1.dat
OSRM ─┘  (OpenStreetMap)  (SceneBuilder) (RFCOMM ch. 29)    gambar kotak, garis, teks (LVGL)
```

App jam hanya menggambar **scene**: daftar kotak, polyline, dan label dalam piksel layar (256 × 402), formatnya di [`watch/cn_scene.h`](watch/cn_scene.h). Dua file dipakai bergantian dengan nomor urut dan CRC-32, jadi file setengah tertulis tidak pernah ditampilkan. Selama scene baru terus datang, layar jam tetap nyala; HP mengirim ulang scene terakhir tiap 4 detik supaya saat berhenti di lampu merah jam tidak mengira HP hilang.

## Privasi

Tidak ada akun, analitik, atau server milik proyek ini. HP hanya berkomunikasi dengan:

- jam, lewat Bluetooth;
- server demo publik [OSRM](https://project-osrm.org/), membawa posisi dan tujuanmu, untuk rute (profil mobil);
- [Photon](https://photon.komoot.io) dan [Nominatim](https://nominatim.org), membawa teks pencarian dan perkiraan posisimu.

Tujuan terakhir hanya disimpan di HP. Data peta © kontributor OpenStreetMap.

## Build sendiri

```sh
# app Android (JDK 17+, Android SDK)
cd android && ./gradlew assembleDebug testDebugUnitTest

# app jam (arm-none-eabi-gcc, Python 3 + numpy + Pillow, clone fit3-toolkit)
python -I <fit3-toolkit>/src/f3x/build_f3x.py watch/companion.c build/companion.f3x --name Companion --icon watch/icon.png
```

Tes tanpa jam: lihat bagian *Build from source* di [README.md](README.md#build-from-source).

## Kontribusi

Issue dan pull request boleh dalam bahasa Indonesia atau Inggris. Lihat [CONTRIBUTING.md](CONTRIBUTING.md). Jangan lampirkan dump firmware, dan samarkan alamat Bluetooth jam di log.

## Lisensi dan kredit

Apache-2.0. Dibangun di atas [fit3-toolkit](https://github.com/yksen/fit3-toolkit) (Apache-2.0). Alamat fungsi `lv_line` pertama kali terlihat di [FitNav](https://github.com/StevenSteel7/FitNav), lalu dicek ulang di emulator; kode FitNav tidak dipakai. Tidak ada firmware, font, atau gambar milik Samsung di repo ini.
