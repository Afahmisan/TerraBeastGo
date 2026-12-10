# TerraBeast GO: Panduan Pengembangan Lanjutan

Dokumen ini untuk developer yang melanjutkan proyek ini. Isinya: cara kerja kode saat ini, aturan yang perlu dijaga, dan daftar bagian yang masih bisa ditingkatkan, diurutkan dari yang paling berdampak.

## 1. Menjalankan proyek

- Butuh Android Studio terbaru dan JDK 17 (toolchain diunduh otomatis lewat Gradle).
- `local.properties` tidak ikut di-commit; Android Studio membuatnya sendiri (berisi `sdk.dir`).
- Build dan test:
  ```
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
  ```
- Peta butuh internet (tile OpenFreeMap). Untuk mencoba tanpa jalan kaki, aktifkan **Virtual Walk** di peta lalu pakai joystick.

## 2. Peta kode

Semua kode ada di `app/src/main/java/id/lumentrail/game/`.

| Folder | Isi | Catatan |
|---|---|---|
| `domain/` | Aturan game murni Kotlin, tanpa Android: spesies, rarity, rumus tangkap, pembuatan dunia, mesin battle, kartu skill | Semua logika game ditaruh di sini supaya bisa di-unit-test |
| `data/` | Room database (`terrabeast_go.db`) dan `GameRepository` | Satu-satunya tempat yang menulis progres pemain |
| `platform/` | Lokasi GPS, sensor, audio (musik dan SFX) | |
| `ui/` | Layar Jetpack Compose. `GameViewModel` mengatur navigasi dan state | |
| `ui/kit/` | Komponen bersama: tema retro (`Px`), panel piksel, sprite, kartu rarity | Pakai ini dulu sebelum membuat komponen baru |
| `ui/battle/` | Layar battle, efek serangan (`BattleFx`), ambience arena, kartu skill | |
| `ui/catching/` | Layar tangkap (AR atau scenery) dan efek orb (`CaptureFx`) | |

Aset:
- `assets/beasts/`, `assets/trainers/`, `assets/items/`: sprite Tuxemon (CC BY-SA).
- `assets/fx/`: strip efek serangan (CC0).
- `assets/cards/`: frame kartu per rarity (buatan proyek ini).
- `res/raw/`: 47 musik dan SFX (CC0). Lagu baru cukup diberi nama `bgm_<mood>_<n>.ogg` dan otomatis masuk playlist.

Test ada di `app/src/test/java/id/lumentrail/game/domain/GameRulesTest.kt`.

## 3. Aturan yang perlu dijaga

1. **Dunia deterministik.** Spawn, arena, dan rival dihitung dari koordinat dan waktu (`World.mix`), tanpa server. Pemain di tempat yang sama harus melihat dunia yang sama. Jangan memakai `Random()` tanpa seed di `World`.
2. **Logika di `domain/`, tampilan di `ui/`.** `BattleEngine` mengirim `Event`; UI hanya menganimasikannya. Fitur battle baru dibuat sebagai event baru, bukan logika di composable.
3. **Warna rarity mengikuti standar umum**: abu-abu Common, hijau Uncommon, biru Rare, ungu Epic, oranye-emas Legendary (`ui/kit/Cards.kt`). Jangan diganti.
4. **Lisensi.** Setiap aset baru harus CC0 atau CC BY / BY-SA dan dicatat di `docs/CREDITS.md`. Jangan memakai aset atau nama resmi Pokémon.
5. **Setiap aturan baru diberi unit test**, terutama angka keseimbangan (peluang tangkap, damage, biaya kartu).

## 4. Yang masih bisa ditingkatkan

### Prioritas tinggi
- **Ukuran APK (~94 MB debug).** Sebagian besar dari musik. Ide: turunkan bitrate OGG, aktifkan R8/minify dan shrinkResources di build release, atau unduh musik saat pertama kali dibuka.
- **Belum ada build release.** Perlu signing config, ProGuard rules (Room, MapLibre), dan ikon adaptif.
- **Curveball belum diuji di HP asli.** Lempar orb sambil memutar jari (`ui/catching/CatchScreen.kt`, konstanta `CURVE_TURN`); kemungkinan ambangnya perlu disetel.
- **Spawn GPS padat baru diuji lewat unit test** (`World.nestSpawns`). Perlu dicoba berjalan sungguhan: apakah jumlahnya terasa pas dan apakah map tetap lancar dengan ~150 marker.
- **Keseimbangan battle.** Training terlalu mudah (bisa menang dalam belasan detik). Angka ada di `Challenge.training()` dan konstanta di `BattleEngine.companion`.

### Gameplay
- Battle dodges now have a 900 ms cooldown and a visible timing cue; a late dodge still counters. The battle Potion now spends a saved Room item, heals half HP, and has a 12-second cooldown. Potions enter level, rival, and raid rewards.
- Battle pauses its engine while Room spends a Potion, then resumes after the heal. Inventory remains the source of truth.
- **Kartu skill** (`SkillCard` di `domain/Battle.kt`): tambah kartu per elemen, deck yang bisa disusun pemain, atau kartu sebagai hadiah raid.
- **Serangan musuh lebih bervariasi**: musuh juga memakai kartu atau pola serangan berbeda per elemen.
- **Raid bersama / PvP**: butuh backend; desain dunia deterministik memudahkan sinkronisasi.
- **Event mingguan**: elemen sarang (`World.nestElement`) bisa dipakai untuk event bertema.
- **Trade dan friend list.**
- **Penyimpanan cloud**: saat ini progres hanya di perangkat (Room). Kehilangan HP berarti kehilangan progres.

### Tampilan dan aksesibilitas
- Layout baru diuji di layar Pixel 6; cek layar kecil (360 dp) dan tablet, terutama tumpukan kartu skill di kanan layar battle.
- Mode hemat animasi untuk HP lama (efek arena dan kartu holo berjalan setiap frame).
- Terjemahan: teks UI masih bahasa Inggris dan hard-coded; pindahkan ke `strings.xml` lalu tambah bahasa Indonesia.
- Ukuran teks pixel sangat kecil di beberapa tempat (6–7 sp); pertimbangkan pengaturan ukuran teks.

### Teknis
- `GameViewModel` sudah besar; layak dipecah per fitur (map, catch, battle).
- Database masih versi 1 tanpa migrasi; sebelum rilis, tambahkan migrasi Room alih-alih destructive.
- Belum ada UI test (Compose test) atau CI. GitHub Actions yang menjalankan `testDebugUnitTest` di setiap PR akan membantu.

## 5. Alur kerja yang disarankan

1. Buat branch per fitur (`feature/nama-fitur`).
2. Tulis atau perbarui test di `GameRulesTest.kt` dulu untuk aturan baru.
3. Jalankan build dan test sebelum push.
4. Catat aset baru di `docs/CREDITS.md`.
