# Arsitektur Liar's Bar: Grand Table (`LiarsBarMC` v2.1.0)

Dokumen ini merangkum audit v2.0.0 serta arsitektur pembaruan v2.1.0 untuk **Purpur/Paper 1.21.11 (Java 21)**.

## 1. Struktur Paket
- `id.liarsbar.core`: `LiarsBarPlugin`, `ConfigManager`, `MessageManager`, `PlayerStatsManager`, `EntityCleanupUtil`, `PlayerSnapshotStorage`, `ProtocolSupport`.
- `id.liarsbar.arena`: `ArenaData`, `ArenaManager`, `TableSeatLayout`, `VenueBuilder`.
- `id.liarsbar.game`: `GameManager`, `RoundManager`, `DeckManager`, `BalanceCalculator`, `PlayerState`, `TurnTimer`, `GameModeType`, `CardType`.
- `id.liarsbar.input`: `GameAction`, `InputTrigger`, `KeybindPreset`, `KeybindManager`, `KeybindGui`.
- `id.liarsbar.cinematic`: `CinematicEngine`, `CinematicDirector`, `CardThrowAnimator`, `CardRevealCinematic`, `RouletteCinematic`, `WinnerCinematic`.
- `id.liarsbar.visual`: `VisibilityService`, `TableVisualManager`, `HologramManager`, `HudManager`, `ParticleFX`, `SoundFX`.
- `id.liarsbar.listener`: `PlayerInputListener`, `SeatProtectionListener`, `SpectatorListener`, `ArenaChatAndCommandListener`, `VoiceChatHook`.
- `id.liarsbar.command`: `LiarsBarCommand`, `LiarsBarTabCompleter`.

## 2. State Machine Pertandingan (`RoundManager.MatchPhase`)
`WAITING_LOBBY` -> `LOBBY_COUNTDOWN` -> `INTRO_CINEMATIC` -> `DEALING_CARDS` -> `ACTIVE_TURN` <-> `THROWING_CARDS` -> `REVEALING_LIAR` -> `ROULETTE_PREPARE` -> `TRIGGER_WINDOW` -> `ROULETTE_PUNISHMENT` -> (`DEALING_CARDS` atau `WINNER_CELEBRATION` -> `WAITING_LOBBY`).

## 3. Titik Perubahan v2.0.0 -> v2.1.0
1. **Fase 0:** `CinematicEngine`, `VisibilityService`, `ProtocolSupport`, `PlayerSnapshotStorage`, `EntityCleanupUtil` registry, Gradle JUnit 5 & pack tasks.
2. **Fase 1:** Privasi kartu server-side, chat bubble ter-escape & blokir chat gugur/spectator, whitelist perintah non-admin, reconnect grace period 45 detik, snapshot disk crash-safe, proteksi teleport/gamemode/elytra/enderpearl, `VoiceChatHook` PROXIMITY/GROUP + mode pidato.
3. **Fase 2:** Revolver 3D per kursi + animasi silinder & peluru terpisah, jendela `TRIGGER_WINDOW` berhitung mundur, dealer acak per ronde, `BalanceCalculator` + `/lb simulate` + Sudden Death, ready-check & round log, serta sistem keybind kustom `/lb keys` + `<key:...>`.
