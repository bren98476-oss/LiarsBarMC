# Liar's Bar: Grand Table (`LiarsBarMC` v2.1.0)

Plugin minigame produksi **Liar's Bar: Grand Table v2.1.0** untuk server **Purpur / Paper 1.21.11 (Java 21)** yang mendukung **2 hingga 40 pemain** dalam satu meja raksasa maupun multi-arena, lengkap dengan `CinematicEngine`, privasi kartu server-side, keybind kustom, kompleks bar bertahap per tick, aula pidato & simulasi, 10 variasi sinematik eliminasi/kemenangan, serta Resource Pack Bar Noir 128px (**kompatibel klien 1.20.1 – 26.3**).

---

## 1. Instalasi & Cara Build `.jar` + Resource Pack

### Prasyarat
- Server **Purpur 1.21.11** (atau Paper 1.21.11) dengan **Java 21**.
- Opsional (Soft-Depend): **Simple Voice Chat** (isolasi suara & mode pidato), **ViaVersion + ViaBackwards** (dukungan klien lama 1.20.1 – 1.21.10).

### Cara Build Lokal (JDK 21 + Gradle)
```bash
# Opsional: regenerasi & validasi tekstur 128px (butuh Python 3 + Pillow)
python3 tools/pack-gen/generate_pack.py
python3 tools/pack-gen/validate_pack.py

# Jalankan unit test JUnit 5, compile JAR v2.1.0, dan paket Resource Pack + SHA-1
gradle test build packResourcePack
```
- **Output Plugin JAR:** `build/libs/LiarsBarMC-2.1.0.jar` -> salin ke folder `plugins/` server.
- **Output Resource Pack:** `build/distributions/LiarsBarPack-2.1.0.zip` (+ `.sha1`).
- **Auto-Build Gratis via GitHub Actions:** Upload folder proyek ini ke repository GitHub -> tab **Actions** -> workflow **Build LiarsBarMC v2.1.0** otomatis menjalankan validator pack, unit test JUnit 5, dan menghasilkan artefak `.jar` + `.zip`.

---

## 2. Panduan Hosting Resource Pack (URL + SHA-1)

File siap pakai: **`LiarsBarPack-2.1.0.zip`** (`385.75 KB`)
- **SHA-1:** `8b910ebce34e1ddbae43e8e8f3f88207822a6bb1`
- **UUID contoh:** `0cc47390-571c-4ba0-a891-e56394d34710`

### Langkah Hosting
1. Unggah `LiarsBarPack-2.1.0.zip` ke host **direct download** (MC-Packs.net, GitHub Releases publik, atau Dropbox dengan akhiran `?dl=1`). Hindari Google Drive.
2. **Opsi A — Dikirim Otomatis Saat Masuk Arena (Direkomendasikan, `required: false`):**
   Isi di `plugins/LiarsBarMC/config.yml`:
   ```yaml
   resource-pack:
     auto-send-on-join: false
     auto-send-on-arena-join: true
     url: "https://DOMAIN_KAMU/LiarsBarPack-2.1.0.zip"
     sha1: "8b910ebce34e1ddbae43e8e8f3f88207822a6bb1"
     required: false
   ```
3. **Opsi B — Pasang Global di `server.properties`:**
   ```properties
   resource-pack=https://DOMAIN_KAMU/LiarsBarPack-2.1.0.zip
   resource-pack-sha1=8b910ebce34e1ddbae43e8e8f3f88207822a6bb1
   resource-pack-id=0cc47390-571c-4ba0-a891-e56394d34710
   require-resource-pack=false
   ```
   *(Jika memakai Opsi B, set `auto-send-on-arena-join: false` di `config.yml` agar tidak mengunduh ganda).*

---

## 3. Daftar Perintah & Permissions

### Pemain (`liarsbar.play` — default: `true`)
| Perintah | Fungsi |
|---|---|
| `/lb join [arena]` | Bergabung ke lobi meja permainan |
| `/lb leave` | Keluar dari lobi, permainan (gugur permanen), atau penonton |
| `/lb ready` | Menandai siap bermain saat `ready-check-enabled: true` |
| `/lb keys [reset]` | Membuka GUI pengaturan kontrol kustom / reset ke preset Pemula |
| `/lb spectate [arena]` | Menonton dari balkon ruang bar |
| `/lb stats [player]` | Melihat rekor statistik pemain (`stats.yml`) |
| `/lb rules` | Menampilkan panduan aturan dengan tombol keybind milikmu |

### Admin (`liarsbar.admin` — default: `op`)
| Perintah | Fungsi |
|---|---|
| `/lb buildarena <nama> <radius\|undo> [standard\|grand]` | Membangun kompleks penuh (Lobi, Cafe, Arcade, Toko, Lorong, Ruang Bermain, Balkon, Aula Pidato) bertahap per tick, atau `undo` dari backup disk |
| `/lb pidato [arena\|skip\|stop]` | Menjalankan pidato mesin ketik (`speech.yml`) di Aula Pidato lalu otomatis menuju Simulasi Cara Main |
| `/lb setpodium [arena]` | Memindahkan titik panggung pidato |
| `/lb simulate <2-40> [game] [NORMAL\|TURBO]` | Menjalankan simulasi Monte Carlo balance durasi & ronde |
| `/lb testfx <nama>` | Preview sinematik: `reveal`, `roulette`, `win`, `classic_blast`, `slow_motion_burst`, `chair_knockback`, `blackout_lights`, `soul_ascension`, `confetti_fireworks`, `golden_rain`, `floating_crown`, `orbit_gold_text`, `liar_king_throne` |
| `/lb create` / `delete` / `settable` / `setlobby` | Manajemen arena & lokasi custom |
| `/lb setmaxplayers` / `setchambers` / `settimer` / `setmode` | Pengaturan kapasitas (2–40), chamber (2–6), timer, dan mode |
| `/lb start` / `stop` / `kick` / `reload` | Kontrol pertandingan & muat ulang `config.yml`, `messages.yml`, `speech.yml` |

---

## 4. Sistem Keybind Kustom (`/lb keys`)

- **Aksi:** `PILIH_KARTU`, `LEMPAR_KARTU`, `TUDUH_BOHONG` (konteks Giliran), `TARIK_PELATUK` (konteks Tembak), dan `FRASA_CEPAT` (konteks Global, menampilkan bubble frasa dengan cooldown).
- **4 Preset:** `Pemula` (default), `Satu Tangan`, `Keyboard Penuh`, dan `Custom` (disimpan per UUID di `keybinds.yml`).
- **Petunjuk Dinamis:** Semua prompt layar (ActionBar, BossBar, `/lb rules`, Pidato, Simulasi) memakai tag MiniMessage `<key:key.swapOffhand>`, `<key:key.drop>`, `<key:key.sneak>`, `<key:key.jump>`, `<key:key.use>`, `<key:key.attack>`, `<key:key.hotbar.N>` sehingga otomatis menyesuaikan menu **Controls** masing-masing klien.

---

## 5. Kompatibilitas Versi Klien (1.20.1 – 26.3)

| Versi Klien | Format Pack | Mekanisme Model Item | Perbedaan Fitur Visual |
|---|---|---|---|
| **1.20.1 – 1.21.3** *(via ViaVersion + ViaBackwards)* | `pack_format: 15` (Base Pack) | `overrides` berbasis `custom_model_data` (`1001–1047`) | Entitas `Mannequin` 1.21.9+ belum ada -> plugin otomatis fallback ke **ArmorStand berpose + Kepala Pemain** via `ProtocolSupport`. |
| **1.21.4 – 1.21.8** | `overlay_1_21_4` (`formats: 46..64`) | `item_model` + `range_dispatch` (`items/*.json`) | Model 3D penuh, `Mannequin` masih fallback ke ArmorStand. |
| **1.21.9 – 1.21.11** *(Native Server)* | `min_format/max_format` (`69..75`) | `item_model` + `CustomModelDataComponent` | **Fitur penuh 100%:** `Mannequin` ber-skin asli, `ItemDisplay`/`TextDisplay` interpolasi, HUD font custom. |
| **26.1 – 26.3** *(via ViaVersion)* | `max_format: [97, 1]` + `overlay_1_21_4` | `item_model` + `range_dispatch` | Fitur penuh 100% dengan overlay modern 1.21.4+. |

---

## 6. Batasan Teknis (Dokumentasi Jujur)

1. **Tombol F5 / Perspektif Kamera Tidak Bisa Diblokir Server:** Server Minecraft tidak memiliki paket untuk melarang tombol F5 di klien. Mitigasi yang kami terapkan adalah **privasi paket server-side** (`VisibilityService`): wajah kartu pemain lain tidak pernah dikirim ke klien lawan (tangan lawan selalu di-mask menjadi `card_back` / kosong, dan display kartu meja pribadi memakai `setVisibleByDefault(false)` khusus pemilik), sehingga kamera F5 tidak membocorkan informasi apa pun.
2. **Keybind Baru di Menu Controls Klien:** Plugin sisi server tidak dapat mendaftarkan entri keybind baru pada layar Options -> Controls klien (itu membutuhkan mod klien). Sistem `/lb keys` bekerja dengan memetakan aksi gameplay ke input bawaan Minecraft yang dapat dideteksi & dibatalkan oleh server.
3. **Kolusi Luar Game (Discord / Voice Eksternal):** Isolasi chat bubble, whitelist perintah, dan integrasi Simple Voice Chat mencegah kebocoran di dalam game, tetapi plugin tidak dapat mencegah pemain berkomunikasi melalui aplikasi eksternal seperti Discord.
4. **Audio di Resource Pack (`sounds.json`):** Paket bawaan melapisi (*layering*) event suara vanilla melalui `assets/liarsbar/sounds.json` (`"type": "event"`) karena tidak menyertakan rekaman `.ogg` berlisensi. Pemilik server dapat mengganti entri tersebut dengan file `.ogg` Mono 44100Hz kustom kapan saja.
5. **Kompilasi `.jar`:** Jika kamu mengunduh paket source code, jalankan `gradle test build` pada lingkungan dengan JDK 21 (atau gunakan workflow GitHub Actions bawaan) untuk menghasilkan `LiarsBarMC-2.1.0.jar`.
