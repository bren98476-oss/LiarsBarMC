# Checklist Uji Manual & QA — `LiarsBarMC` v2.1.0

Gunakan daftar ini untuk memverifikasi seluruh fitur di server **Purpur 1.21.11** sebelum rilis produksi:

## 1. Build & Unit Test
- [ ] Jalankan `python3 tools/pack-gen/validate_pack.py` -> hasil `VALIDATION PASSED: 0 errors!`.
- [ ] Jalankan `gradle test build packResourcePack` -> seluruh 4 kelas unit test JUnit 5 lulus, `LiarsBarMC-2.1.0.jar` dan `LiarsBarPack-2.1.0.zip` (+ `.sha1`) terbuat bersih tanpa error kompilasi.

## 2. Pengujian Skala Pemain (2, 8, 32, 40 Pemain)
- [ ] **2 Pemain:** Dek 10 kartu, 6 chamber 1 peluru, seluruh alur ronde (dealing -> lempar -> tuduh -> reveal -> trigger window -> menang) berjalan tanpa bug.
- [ ] **8 Pemain:** Radius meja otomatis pas, privasi kartu tangan & display pribadi hanya terlihat pemilik, F5 tidak membocorkan kartu lawan.
- [ ] **32 Pemain (`preset grand`):** `/lb buildarena grandtable 11 grand` selesai bertahap tanpa TPS drop; `BalanceCalculator` menurunkan chamber ke 3 + Sudden Death ronde #10; cek `/spark profiler` tetap stabil 20.0 TPS.
- [ ] **40 Pemain:** Batas `max-entities-per-arena` terjaga, intro jalan masuk berjalan dengan stagger 2 tick, tidak ada entitas tertinggal setelah selesai.

## 3. Keamanan, Privasi, & Edge Case
- [ ] **Chat Bubble & Anti-Injection:** Pemain hidup mengirim `<red><click:run_command:/op x>hack</click>` -> tampil teks polos di bubble, tidak masuk chat global, tidak mengeksekusi tag.
- [ ] **Pemain Gugur / Penonton:** Chat ditolak tanpa bubble; `/msg`, `/tell`, `/minecraft:msg`, `/me`, `/say`, `/w` semua diblokir non-admin; `/lb leave`, `/lb rules`, `/lb stats`, `/lb keys` tetap bisa.
- [ ] **Disconnect & Reconnect (< 45d):** Putus koneksi saat giliran aktif & saat menunggu -> auto-throw/skip tanpa macet; login ulang < 45d -> kursi, kartu, dan HUD pulih penuh.
- [ ] **Disconnect Timeout (> 45d):** Pemain otomatis gugur, jasad muncul, kartu keluar dari permainan, dan pemenang ditentukan bila tersisa 1 orang.
- [ ] **`/lb stop` di Tengah Game:** Semua pemain kembali ke inventori/lokasi/gamemode awal, 0 entitas `Display`/`Mannequin`/`ArmorStand` tertinggal.
- [ ] **Server Restart / Crash di Tengah Game:** Matikan paksa server saat pertandingan aktif -> nyalakan lagi -> startup cleanup menghapus entitas yatim (`EntityCleanupUtil.purgeAllOrphanEntities`) -> pemain login -> `PlayerSnapshotStorage` memulihkan inventori, armor, XP, lokasi, dan gamemode dari disk.

## 4. Voice Chat, Keybind, Pidato, & Sinematik
- [ ] **Tanpa Simple Voice Chat:** Jalankan server tanpa plugin `voicechat` -> tidak ada `NoClassDefFoundError` atau warning crash saat join, eliminasi, maupun `/lb pidato`.
- [ ] **Dengan Simple Voice Chat:** Pemain gugur otomatis pindah ke grup spectator terisolasi dan kembali ke channel lama saat `/lb leave` / game selesai.
- [ ] **Ganti Keybind (`/lb keys`):** Uji preset `Pemula`, `Satu Tangan`, `Keyboard Penuh`, dan `Custom` (cek deteksi konflik). Ubah tombol *Swap Hands* di menu **Controls** klien -> pastikan prompt `<key:key.swapOffhand>` di ActionBar, BossBar, `/lb rules`, dan simulasi ikut berubah.
- [ ] **Aula Pidato & Simulasi:** Jalankan `/lb pidato` -> teks mesin ketik tampil di atas kepala owner, audiens duduk di kursi aula, `/lb pidato skip` langsung memicu simulasi aman 3-4 pemain (peluru kosong).
- [ ] **Preview 10 Variasi Sinematik:** Uji `/lb testfx` untuk ke-5 eliminasi dan ke-5 kemenangan -> tidak ada entitas tersisa setelah selesai.

## 5. Kompatibilitas Klien Lama (1.20.1 via ViaVersion + ViaBackwards)
- [ ] Join server Purpur 1.21.11 memakai klien **1.20.1** (ViaVersion + ViaBackwards) dengan `LiarsBarPack-2.1.0.zip`.
- [ ] Pastikan kartu 128px, revolver, tombol, dan dekorasi ter-render lewat `overrides` (`custom_model_data`).
- [ ] Pastikan jasad eliminasi dan dummy simulasi tampil sebagai **ArmorStand + Kepala Pemain** (fallback otomatis dari `Mannequin`).
