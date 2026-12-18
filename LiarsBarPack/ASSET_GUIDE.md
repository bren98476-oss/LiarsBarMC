# Panduan Tekstur, Audio, & Export Blockbench (Minecraft 1.21.11)

Resource Pack ini sudah dilengkapi **tekstur pixel-art `.png` siap pakai** sehingga langsung tampil tanpa *missing texture* di Minecraft 1.21.11 (`pack_format: 75`). Apabila tim artist ingin mengganti model 3D kustom dari **Blockbench** atau mengisi rekaman suara `.ogg`, ikuti standar berikut:

## 1. Struktur & Penamaan Tekstur PNG (`assets/liarsbar/textures/`)
- **Kartu Remi (`64x64` atau `128x128` PNG):**
  - `item/card_king.png` — Muka kartu King (emas vintage gelap)
  - `item/card_queen.png` — Muka kartu Queen (ungu royal)
  - `item/card_ace.png` — Muka kartu As (merah darah)
  - `item/card_joker.png` — Muka kartu Joker (cyan/neon badut misterius)
  - `item/card_back.png` — Punggung kartu ornamen bar mewah
  - `item/card_edge.png` — Sisi ketebalan kertas kartu (`16x16`)
- **Revolver & Efek Tembakan:**
  - `item/revolver_metal.png`, `item/revolver_wood.png`, `item/revolver_brass.png`
  - `item/muzzle_flash.png` (`32x32` PNG dengan alpha transparan)
- **Kertas Tally Meja (`64x64` PNG):**
  - `item/tally_0.png` s/d `item/tally_6.png` (0 sampai 6 garis coretan merah)
- **Tombol Hotbar & Properti Bar:**
  - `item/btn_play.png`, `item/btn_liar.png`
  - `item/glass_whiskey.png`, `item/lamp_shade.png`
- **Glyph HUD BossBar (`16x16` PNG):**
  - `font/icon_king.png` (`\uE001`), `font/icon_queen.png` (`\uE002`), `font/icon_ace.png` (`\uE003`), `font/icon_joker.png` (`\uE004`)
  - `font/icon_bullet_empty.png` (`\uE005`), `font/icon_bullet_live.png` (`\uE006`), `font/icon_timer.png` (`\uE007`)

## 2. Export Model 3D dari Blockbench ke 1.21.11
1. Buat proyek **Java Block/Item** di Blockbench.
2. Pastikan skala `display -> fixed` menghadap sumbu Z dengan titik pusat di `[8, 8, 8]` karena entitas `ItemDisplay` menggunakan transformasi `FIXED` secara default.
3. Export melalui **File -> Export -> Export Block/Item Model (`.json`)** ke `assets/liarsbar/models/item/<nama_item>.json`.
4. Pastikan file pasangan `assets/liarsbar/items/<nama_item>.json` mengarah ke `"model": "liarsbar:item/<nama_item>"` (format wajib Minecraft 1.21.4 – 1.21.11).

## 3. Penempatan File Suara Custom (`.ogg` Vorbis, **Mono** 44100Hz)
> **Penting:** Gunakan format **Ogg Vorbis MONO (1 Channel)** agar efek suara 3D posisional di sekitar meja besar berfungsi akurat sesuai jarak kursi pemain! (Kecuali `bar_ambience.ogg` dan `victory_fanfare.ogg` boleh Stereo).

- `assets/liarsbar/sounds/card/card_deal.ogg`
- `assets/liarsbar/sounds/card/card_throw.ogg`
- `assets/liarsbar/sounds/card/card_flip.ogg`
- `assets/liarsbar/sounds/sfx/call_liar_dramatic.ogg`
- `assets/liarsbar/sounds/sfx/heartbeat.ogg`
- `assets/liarsbar/sounds/sfx/victory_fanfare.ogg`
- `assets/liarsbar/sounds/revolver/revolver_spin.ogg`
- `assets/liarsbar/sounds/revolver/revolver_click.ogg`
- `assets/liarsbar/sounds/revolver/revolver_bang.ogg`
- `assets/liarsbar/sounds/ambience/bar_ambience.ogg`
