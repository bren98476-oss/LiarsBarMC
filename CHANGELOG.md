# Changelog `LiarsBarMC` v2.1.0 (dari v2.0.0)

Status jujur setiap butir spesifikasi:

## Fase 0 — Audit & Fondasi
- **[SELESAI]** 0.1 Audit seluruh 35 berkas v2.0.0, `docs/ARCHITECTURE.md`, dan `docs/PLAN.md`.
- **[SELESAI]** 0.2 Bump versi ke `2.1.0`, Gradle tasks (`test`, `jar`, `generateResourcePack`, `validateResourcePack`, `packResourcePack` + SHA-1, `releaseAll`) dan CI GitHub Actions.
- **[SELESAI]** 0.3 `CinematicEngine` (timeline tick, keyframe, 6 fungsi easing, kamera rig + cleanup `try/finally`, degradasi otomatis TPS < 18).
- **[SELESAI]** 0.4 `VisibilityService` (`setVisibleByDefault(false)`, `showEntity`/`hideEntity`, `sendEquipmentChange`).
- **[SEBAGIAN]** 0.5 Unit test JUnit 5 (`DeckManagerTest`, `BalanceCalculatorTest`, `CommandWhitelistAndKeybindTest`, `CinematicAndVenueLogicTest`) telah ditulis lengkap, namun belum dieksekusi di sandbox karena ketiadaan JDK 21/`javac`/Gradle (siap dijalankan via `gradle test` / GitHub Actions).

## Fase 1 — Keamanan, Privasi, Stabilitas
- **[SELESAI]** 1.1 Privasi kartu server-side (`VisibilityService` masking tangan & display meja privat).
- **[SELESAI]** 1.2 Chat pemain hidup -> bubble `TextDisplay` ter-escape dengan rate-limit & batas panjang; blokir chat pemain gugur/penonton; whitelist ketat perintah non-admin (termasuk blokir namespace `minecraft:msg` dll.).
- **[SELESAI]** 1.3 Anti-curang F5 melalui privasi data server-side + dokumentasi jujur di `README.md`.
- **[SELESAI]** 1.4 Reconnect grace period (45 detik default), edge case `/lb leave` di tengah challenge/roulette, snapshot ke DISK (`PlayerSnapshotStorage`), proteksi anti teleport/gamemode/elytra/enderpearl/entity meja, multi-arena terisolasi.
- **[SELESAI]** 1.5 Integrasi `VoiceChatHook` (mode `PROXIMITY`/`GROUP`, isolasi spectator, mode pidato, restore grup lama, aman tanpa plugin voicechat).

## Fase 2 — Gameplay Meja, Balance, & Keybind
- **[SELESAI]** 2.1 Revolver per kursi di meja, animasi angkat -> buka silinder -> masuk peluru (1 atau 2 untuk Double-Barrel) -> putar silinder sheriff -> arahkan ke kepala, RNG tetap server-side.
- **[SELESAI]** 2.2 Fase `TRIGGER_WINDOW` (BossBar hitung mundur 8 detik default, prompt `<key:...>`, `AUTO_FIRE | WAIT_EXTRA`, pemain tetap bisa chat bubble kata terakhir).
- **[SELESAI]** 2.3 Dealer acak tiap ronde + animasi dealing kartu tertutup secara batch dari kursi dealer.
- **[SELESAI]** 2.4 Alur ronde terkunci: bagi kartu -> giliran -> reveal -> prepare revolver -> trigger window -> eliminasi/lanjut.
- **[SELESAI]** 2.5 `BalanceCalculator` (4 pemain persis klasik 6/6/6/2; skala 12-40 pemain + Sudden Death) & `/lb simulate` + tabel Monte Carlo 1.000 game di `docs/BALANCE_SIMULATION.md`.
- **[SELESAI]** 2.6 [BONUS] Ready-check `/lb ready`, round log di sidebar, detak jantung tegang saat chamber hampir penuh, label kursi status lengkap.
- **[SELESAI]** 2.7 Sistem keybind kustom (`KeybindManager`, `KeybindGui` `/lb keys`, 4 preset, deteksi konflik, debounce, `keybinds.yml`, tag `<key:...>` + fallback, opsi konfirmasi ganda tarik pelatuk, frasa cepat).

## Fase 3 — Venue, Pidato, Intro
- **[SELESAI]** 3.1 Rebuild `VenueBuilder` bertahap per tick (`venue-build-blocks-per-tick`), backup undo ke DISK, kompleks penuh (Lobi, Cafe, Arcade, Toko, Lorong, Ruang Bermain, Balkon, Aula Pidato), preset `standard` & `grand`, dan dekorasi `ItemDisplay` custom.
- **[SELESAI]** 3.2 Aula Pidato (`SpeechDirector`, `speech.yml`, `/lb pidato [arena|skip|stop]`, `/lb setpodium`, kursi aula nyata, teks mesin ketik `TextDisplay` di atas kepala owner + subtitle per-keybind audiens + kamera + voice isolation).
- **[SELESAI]** 3.3 Simulasi Cara Main (`TutorialSimulation`: 3-4 pemain acak / dummy fallback, ronde aman peluru kosong, prompt `<key:...>` tiap langkah, highlight glow & panah, auto-lanjut, kamera penonton).
- **[SELESAI]** 3.4 Intro Start Game (`StartWalkIntroCinematic`: pencar ke Cafe/Arcade/Toko/Lobi -> berjalan lewat lorong ke kursi -> duduk, stagger untuk >24 pemain, bisa di-skip lewat config).

## Fase 4 — Sinematik Final, Texture Pack, Dokumentasi
- **[SELESAI]** 4.1 5 variasi eliminasi berbobot berbasis `CinematicEngine` (`CLASSIC_BLAST`, `SLOW_MOTION_BURST`, `CHAIR_KNOCKBACK`, `BLACKOUT_LIGHTS`, `SOUL_ASCENSION`) + `/lb testfx`.
- **[SELESAI]** 4.2 5 variasi kemenangan berbobot berbasis `CinematicEngine` (`CONFETTI_FIREWORKS`, `GOLDEN_RAIN`, `FLOATING_CROWN`, `ORBIT_GOLD_TEXT`, `LIAR_KING_THRONE`) + rekap statistik.
- **[SELESAI]** 4.3 Resource Pack resmi `LiarsBarPack-2.1.0.zip` + SHA-1, generator prosedural Pillow 128px Bar Noir (`tools/pack-gen/generate_pack.py`), validator 0-error (`tools/pack-gen/validate_pack.py`), multi-versi **1.20.1 – 26.3** (`overrides` + `overlay_1_21_4`), dual `item_model` + `custom_model_data`, dan fallback ViaVersion (`ProtocolSupport`).
  - *Catatan jujur audio:* `sounds.json` melapisi event suara vanilla karena sandbox tidak menyediakan rekaman `.ogg` custom.
- **[TIDAK BISA DI SANDBOX]** 4.4 Kompilasi biner `LiarsBarMC-2.1.0.jar` belum bisa dieksekusi di sandbox tanpa JDK 21/`javac`/Gradle — gunakan `gradle releaseAll` secara lokal atau GitHub Actions `.github/workflows/build.yml`.
