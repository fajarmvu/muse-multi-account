# Muse Multi-Account — AdPai (`com.adpai.musemulti`)

Fork dari hasil bedah `/rea` APK `MuseMultiAccount-v0.22` (lihat
`../musemultiaccount-rea/FINDINGS.md`). Dibangun ulang dari temuan, bukan
dengan menyalin APK-nya.

## Yang diganti dari aslinya

| Asli | Versi AdPai ini |
|---|---|
| Paket `com.masdien.musemulti` | **`com.adpai.musemulti`** (namespace + applicationId + semua `package` Kotlin + authority implisit) |
| Tema AppCompat lama (`Theme.MuseMultiAccount`) | **Material Design 3 / Material You**: parent `Theme.Material3.DynamicColors.DayNight.NoActionBar`, palet tonal terracotta Muse sebagai fallback, `values-night/themes.xml` untuk mode gelap, kartu `MaterialCardView` radius 24dp, tombol pil radius 20dp, `ExtendedFloatingActionButton`, `Chip` assist, `MaterialAlertDialogBuilder`, `TextInputLayout` outline |
| Dashboard dibangun programmatic mentah | Layout XML M3: `activity_main.xml` + `item_account.xml` (avatar lingkaran warna slot, chip Belum dibaca / Terakhir dibuka / Bisukan) |
| Update checker ke `sansandyy162-stack/muse-multi-account` | Ke `fajarmvu/muse-multi-account` — **ganti `REPO` di `UpdateChecker.kt` sebelum publish pertama** |
| Versi | `1.0.0` (versionCode 1) — aplikasi baru, bukan lanjutan versionCode 22 aslinya |

## Yang dipertahankan (inti cara kerjanya)

- **Bukan API — WebView wrapper ke `https://muse.ai`.** Tidak ada backend, token, atau API key.
- **1 Activity + 1 proses per slot (10 slot):** `dhy`, `elio`, `myon`, `acc_04`–`acc_10`.
  Isolasi sesi lewat `MuseApplication.onCreate` → `WebView.setDataDirectorySuffix(slotId)`,
  jadi cookie tiap akun terpisah.
- **Notifikasi "Muse selesai menjawab":** JS bridge `MuseNotifyBridge` — `MutationObserver`
  + interval 1,5 detik, deteksi tombol Stop (stop / berhenti / hentikan), kirim 140
  karakter balasan assistant terakhir ke `NotificationHelper`.
- **Dashboard:** `AccountStore` (`muse_accounts`), `DashboardStore` (`muse_dashboard`:
  login, belum dibaca, balasan hari ini, terakhir dibuka, bisu, warna), `BadgeHelper`.
- **Lainnya:** tombol ganti akun mengambang (draggable, posisi tersimpan), download via
  `DownloadManager` (cookie ikut), file chooser, hapus akun = hapus sesi loginnya.

## Build

Butuh Android Studio (Hedgehog ke atas) + JDK 17. Tidak bisa di-build di sandbox
ini (tidak ada JDK / Android SDK di sana — verifikasi di sini hanya level kode).

1. Buka folder ini di Android Studio (`File > Open`).
2. Biarkan Gradle sync (AGP 8.5.2, Kotlin 2.0.20, compileSdk/targetSdk 35, minSdk 28).
3. `Run > Run 'app'` ke HP / emulator.
4. Login tiap akun Muse di slotnya masing-masing.

## Uji yang wajib dilakukan di HP (belum terverifikasi)

1. Login 3 akun berbeda di 3 slot → buka slot lain, pastikan tidak ikut login / tertimpa.
2. Kirim prompt di akun A, pindah ke akun B → notifikasi "Muse selesai menjawab • <nama A>" muncul dengan cuplikan balasan.
3. Hapus akun → buka lagi slot itu, harus minta login ulang.
4. Cek terang + gelap (ikut sistem), dan di Android 12+ warna mengikuti wallpaper (Dynamic Color).
5. Download file dari dalam Muse → masuk folder Download.

## Struktur

```
app/src/main/
  AndroidManifest.xml            # 10 activity akun, masing-masing android:process=":acc_xxx"
  java/com/adpai/musemulti/
    MuseApplication.kt           # setDataDirectorySuffix per proses
    AccountRegistry.kt           # 10 slot
    SlotActivities.kt            # subclass tipis per slot
    MuseActivity.kt              # WebView + JS bridge + tombol switch + download
    MainActivity.kt              # dashboard M3
    AccountStore.kt  DashboardStore.kt  NotificationHelper.kt  UpdateChecker.kt
  res/values/themes.xml  colors.xml  strings.xml  dimens.xml
  res/values-night/themes.xml    # varian gelap M3
  res/layout/activity_main.xml  item_account.xml  activity_muse.xml
```
