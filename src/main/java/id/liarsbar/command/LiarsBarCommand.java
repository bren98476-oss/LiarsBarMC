package id.liarsbar.command;

import id.liarsbar.arena.ArenaData;
import id.liarsbar.arena.ArenaManager;
import id.liarsbar.arena.VenueBuilder;
import id.liarsbar.core.ConfigManager;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.core.MessageManager;
import id.liarsbar.core.PlayerStatsManager.StatEntry;
import id.liarsbar.game.BalanceCalculator;
import id.liarsbar.game.BalanceCalculator.SimulationResult;
import id.liarsbar.game.GameManager;
import id.liarsbar.game.GameModeType;
import id.liarsbar.game.RoundManager;
import id.liarsbar.input.GameAction;
import id.liarsbar.input.KeybindGui;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class LiarsBarCommand implements CommandExecutor {

    private final LiarsBarPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public LiarsBarCommand(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        if (args.length == 0) {
            sendHelpMenu(sender);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            // ================= COMMAND PEMAIN (liarsbar.play) =================
            case "join" -> {
                if (!checkPlayPerm(sender)) return true;
                Player player = requirePlayer(sender);
                if (player == null) return true;
                if (plugin.getGameManager().isPlayerInAnyArena(player.getUniqueId())) {
                    RoundManager current = plugin.getGameManager().getPlayerRoundManager(player.getUniqueId());
                    msg.send(player, "lobby.already-joined", "arena", current.getArena().getName());
                    return true;
                }
                ArenaData arena = resolveTargetArena(sender, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                plugin.getGameManager().getOrCreateRoundManager(arena).joinLobby(player);
            }

            case "leave" -> {
                if (!checkPlayPerm(sender)) return true;
                Player player = requirePlayer(sender);
                if (player == null) return true;
                RoundManager rm = plugin.getGameManager().getPlayerRoundManager(player.getUniqueId());
                if (rm == null) {
                    msg.send(player, "lobby.not-in-arena");
                    return true;
                }
                rm.leavePlayer(player, false, false);
            }

            case "ready" -> {
                if (!checkPlayPerm(sender)) return true;
                Player player = requirePlayer(sender);
                if (player == null) return true;
                RoundManager rm = plugin.getGameManager().getPlayerRoundManager(player.getUniqueId());
                if (rm == null) {
                    msg.send(player, "lobby.not-in-arena");
                    return true;
                }
                rm.toggleReady(player);
            }

            case "keys" -> {
                if (!checkPlayPerm(sender)) return true;
                Player player = requirePlayer(sender);
                if (player == null) return true;
                if (args.length >= 2 && "reset".equalsIgnoreCase(args[1])) {
                    plugin.getKeybindManager().resetProfile(player.getUniqueId());
                    msg.send(player, "keybinds.reset-done");
                    return true;
                }
                new KeybindGui(plugin, player).open();
            }

            case "spectate" -> {
                if (!checkPlayPerm(sender)) return true;
                Player player = requirePlayer(sender);
                if (player == null) return true;
                ArenaData arena = resolveTargetArena(sender, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                plugin.getGameManager().getOrCreateRoundManager(arena).joinSpectator(player);
            }

            case "stats" -> {
                if (!checkPlayPerm(sender)) return true;
                StatEntry entry;
                if (args.length >= 2) {
                    Player onlineTarget = Bukkit.getPlayerExact(args[1]);
                    entry = onlineTarget != null
                            ? plugin.getStatsManager().getOrCreate(onlineTarget.getUniqueId(), onlineTarget.getName())
                            : plugin.getStatsManager().findByName(args[1]);
                    if (entry == null) {
                        msg.send(sender, "general.player-not-found", "player", msg.escapePlayerInput(args[1]));
                        return true;
                    }
                } else {
                    Player player = requirePlayer(sender);
                    if (player == null) return true;
                    entry = plugin.getStatsManager().getOrCreate(player.getUniqueId(), player.getName());
                }
                sendStatsCard(sender, entry);
            }

            case "rules" -> {
                if (!checkPlayPerm(sender)) return true;
                sendRulesGuide(sender);
            }

            // ================= COMMAND ADMIN (liarsbar.admin) =================
            case "simulate" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb simulate <jumlah_pemain 2-40> [jumlah_game] [NORMAL|TURBO]"));
                    return true;
                }
                try {
                    int players = Math.max(2, Math.min(40, Integer.parseInt(args[1])));
                    int games = args.length >= 3 ? Math.max(10, Math.min(3000, Integer.parseInt(args[2]))) : 500;
                    GameModeType mode = args.length >= 4 ? GameModeType.fromString(args[3]) : plugin.getConfigManager().getDefaultMode();
                    ConfigManager cfg = plugin.getConfigManager();
                    SimulationResult res = BalanceCalculator.simulateMonteCarlo(
                            players, games, mode, cfg.getDefaultChambers(),
                            cfg.isAutoScaleLargeTables(), cfg.isSuddenDeathEnabled(), cfg.getSuddenDeathStartRound(),
                            System.nanoTime()
                    );
                    sender.sendMessage(mm.deserialize(
                            "<dark_gray><st>                                                      </st>\n"
                                    + " <gradient:#f5af19:#f12711><bold>♠ SIMULASI MONTE CARLO BALANCE ♠</bold></gradient>\n"
                                    + " <gray>• Konfigurasi:</gray> <yellow>" + res.playerCount() + " Pemain</yellow> | Mode <gold>" + mode.name()
                                    + "</gold> | <aqua>" + res.gamesSimulated() + " Game</aqua>\n"
                                    + " <gray>• Profil Dek:</gray> <white>" + res.profile().deckSize() + " kartu</white> (" + res.profile().suitCountEach()
                                    + " tiap suit, <aqua>" + res.profile().jokerCount() + " Joker</aqua>)\n"
                                    + " <gray>• Revolver:</gray> <red>" + res.profile().chambers() + " Chamber</red> | Peluru Awal: <gold>"
                                    + res.profile().startingBullets() + "</gold> | Sudden Death: <yellow>Ronde #" + res.profile().suddenDeathStartRound() + "</yellow>\n"
                                    + " <gray>• Rata-rata Ronde:</gray> <green><bold>" + String.format("%.1f", res.averageRounds()) + " ronde</bold></green> "
                                    + "<dark_gray>(min " + res.minRounds() + ", maks " + res.maxRounds() + ")</dark_gray>\n"
                                    + " <gray>• Estimasi Durasi:</gray> <aqua><bold>" + String.format("%.1f menit", res.estimatedMinutes()) + "</bold></aqua>\n"
                                    + "<dark_gray><st>                                                      </st>"
                    ));
                } catch (NumberFormatException ex) {
                    sender.sendMessage(mm.deserialize("<red>Jumlah pemain dan jumlah game harus berupa angka bulat!"));
                }
            }

            case "create" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb create <nama_arena>"));
                    return true;
                }
                String name = args[1].toLowerCase();
                ArenaManager am = plugin.getArenaManager();
                if (am.exists(name)) {
                    msg.send(sender, "admin.arena-exists", "arena", name);
                    return true;
                }
                ArenaData created = am.createArena(name);
                plugin.getGameManager().getOrCreateRoundManager(created);
                msg.send(sender, "admin.arena-created", "arena", name);
            }

            case "delete" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb delete <nama_arena>"));
                    return true;
                }
                String name = args[1].toLowerCase();
                ArenaManager am = plugin.getArenaManager();
                if (!am.exists(name)) {
                    msg.send(sender, "general.unknown-arena", "arena", name);
                    return true;
                }
                plugin.getGameManager().removeRoundManager(name);
                if (am.getVenueBuilder().hasUndoSnapshot(name)) am.getVenueBuilder().restoreVenueSync(name);
                am.deleteArena(name);
                msg.send(sender, "admin.arena-deleted", "arena", name);
            }

            case "buildarena" -> {
                if (!checkAdminPerm(sender)) return true;
                Player admin = requirePlayer(sender);
                if (admin == null) return true;
                if (args.length < 3) {
                    admin.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb buildarena <nama_arena> <radius_meja|undo> [standard|grand]"));
                    return true;
                }
                String name = args[1].toLowerCase();
                ArenaManager am = plugin.getArenaManager();

                if ("undo".equalsIgnoreCase(args[2]) || "restore".equalsIgnoreCase(args[2])) {
                    RoundManager rm = plugin.getGameManager().getRoundManager(name);
                    if (rm != null && rm.isRunning()) rm.stopMatch(true);
                    if (!am.getVenueBuilder().hasUndoSnapshot(name)) {
                        msg.send(admin, "admin.arena-no-undo", "arena", name);
                        return true;
                    }
                    msg.send(admin, "admin.arena-restoring", "arena", name);
                    am.getVenueBuilder().restoreVenueBatched(name, restored -> {
                        if (admin.isOnline()) {
                            msg.send(admin, "admin.arena-restored", "arena", name, "blocks", String.valueOf(restored));
                        }
                    });
                    return true;
                }

                double radius;
                try {
                    radius = Double.parseDouble(args[2]);
                } catch (NumberFormatException ex) {
                    admin.sendMessage(mm.deserialize("<red>Radius meja harus berupa angka (contoh: 6 atau 10) atau kata 'undo'."));
                    return true;
                }
                String preset = args.length >= 4 ? args[3].toLowerCase() : (radius >= 9.0 ? "grand" : "standard");

                ArenaData arena = am.exists(name) ? am.getArena(name) : am.createArena(name);
                RoundManager existingRm = plugin.getGameManager().getOrCreateRoundManager(arena);
                if (existingRm.isRunning()) existingRm.stopMatch(true);

                msg.send(admin, "admin.arena-building", "arena", name, "preset", preset, "radius", String.format("%.1f", radius));
                am.getVenueBuilder().buildBarVenueBatched(name, admin.getLocation(), radius, arena.getTableShape(), preset, built -> {
                    arena.setVenuePreset(built.preset());
                    arena.setCustomTableRadius(radius);
                    arena.setTableCenter(built.tableSurfaceCenter());
                    arena.setLobbyLocation(built.lobbySpawn());
                    arena.setPodiumLocation(built.podiumLocation());
                    arena.setDemoTableLocation(built.demoTableCenter());
                    arena.setCorridorEntryLocation(built.corridorEntry());
                    arena.setComplexSpawnPoints(built.complexSpawns());
                    arena.setAuditoriumSeatLocations(built.auditoriumSeats());
                    arena.setBoundaryBox(built.tableSurfaceCenter().getWorld().getName(), built.roomBoundary());
                    am.saveArenas();
                    if (admin.isOnline()) {
                        admin.teleport(built.lobbySpawn());
                        msg.send(admin, "admin.arena-built", "arena", name, "radius", String.format("%.1f", radius));
                    }
                });
            }

            case "setpodium" -> {
                if (!checkAdminPerm(sender)) return true;
                Player admin = requirePlayer(sender);
                if (admin == null) return true;
                ArenaData arena = resolveTargetArena(admin, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                arena.setPodiumLocation(admin.getLocation());
                plugin.getArenaManager().saveArenas();
                msg.send(admin, "admin.podium-set", "arena", arena.getName());
            }

            case "pidato" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length >= 2 && "skip".equalsIgnoreCase(args[1])) {
                    if (plugin.getSpeechDirector().skipSpeech()) msg.send(sender, "admin.speech-skipped");
                    else msg.send(sender, "admin.speech-none-active");
                    return true;
                }
                if (args.length >= 2 && "stop".equalsIgnoreCase(args[1])) {
                    if (plugin.getSpeechDirector().stopAll()) msg.send(sender, "admin.speech-stopped");
                    else msg.send(sender, "admin.speech-none-active");
                    return true;
                }
                Player owner = requirePlayer(sender);
                if (owner == null) return true;
                ArenaData arena = resolveTargetArena(owner, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                plugin.getSpeechDirector().startSpeech(owner, arena);
                msg.send(owner, "admin.speech-started", "arena", arena.getName());
            }

            case "settable" -> {
                if (!checkAdminPerm(sender)) return true;
                Player admin = requirePlayer(sender);
                if (admin == null) return true;
                String name = args.length >= 2 ? args[1].toLowerCase() : plugin.getConfigManager().getDefaultArena();
                ArenaManager am = plugin.getArenaManager();
                ArenaData arena = am.exists(name) ? am.getArena(name) : am.createArena(name);
                arena.setTableCenter(admin.getLocation());
                arena.recomputeDefaultBoundary();
                am.saveArenas();
                plugin.getGameManager().getOrCreateRoundManager(arena);
                msg.send(admin, "admin.table-set", "arena", arena.getName());
            }

            case "setlobby" -> {
                if (!checkAdminPerm(sender)) return true;
                Player admin = requirePlayer(sender);
                if (admin == null) return true;
                if (args.length < 2) {
                    admin.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb setlobby <nama_arena>"));
                    return true;
                }
                ArenaData arena = resolveExistingArena(admin, args[1]);
                if (arena == null) return true;
                arena.setLobbyLocation(admin.getLocation());
                plugin.getArenaManager().saveArenas();
                msg.send(admin, "admin.lobby-set", "arena", arena.getName());
            }

            case "setmaxplayers" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 3) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb setmaxplayers <nama_arena> <2-" + plugin.getConfigManager().getHardMaxPlayers() + ">"));
                    return true;
                }
                ArenaData arena = resolveExistingArena(sender, args[1]);
                if (arena == null) return true;
                try {
                    ConfigManager cfg = plugin.getConfigManager();
                    int clamped = Math.max(cfg.getMinPlayers(), Math.min(cfg.getHardMaxPlayers(), Integer.parseInt(args[2])));
                    arena.setMaxPlayers(clamped);
                    plugin.getArenaManager().saveArenas();
                    msg.send(sender, "admin.maxplayers-set", "arena", arena.getName(), "max", String.valueOf(clamped));
                } catch (NumberFormatException ex) {
                    sender.sendMessage(mm.deserialize("<red>Masukkan jumlah pemain berupa angka bulat yang valid!"));
                }
            }

            case "setchambers" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb setchambers <nama_arena> <2-6>"));
                    return true;
                }
                ArenaData arena = args.length == 2 ? resolveTargetArena(sender, null) : resolveExistingArena(sender, args[1]);
                String numArg = args.length == 2 ? args[1] : args[2];
                if (arena == null) return true;
                try {
                    int chambers = Math.max(2, Math.min(6, Integer.parseInt(numArg)));
                    arena.setMaxChambers(chambers);
                    plugin.getArenaManager().saveArenas();
                    msg.send(sender, "admin.chambers-set", "arena", arena.getName(), "chambers", String.valueOf(chambers));
                } catch (NumberFormatException ex) {
                    sender.sendMessage(mm.deserialize("<red>Masukkan angka chamber antara 2 sampai 6!"));
                }
            }

            case "settimer" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 3) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb settimer <nama_arena> <detik (0 = dinamis)>"));
                    return true;
                }
                ArenaData arena = resolveExistingArena(sender, args[1]);
                if (arena == null) return true;
                try {
                    int sec = Math.max(0, Math.min(120, Integer.parseInt(args[2])));
                    arena.setCustomTurnSeconds(sec);
                    plugin.getArenaManager().saveArenas();
                    msg.send(sender, "admin.timer-set", "arena", arena.getName(), "seconds", String.valueOf(sec));
                } catch (NumberFormatException ex) {
                    sender.sendMessage(mm.deserialize("<red>Masukkan batas waktu dalam detik!"));
                }
            }

            case "setmode" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 3) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb setmode <nama_arena> <NORMAL|TURBO>"));
                    return true;
                }
                ArenaData arena = resolveExistingArena(sender, args[1]);
                if (arena == null) return true;
                GameModeType mode = GameModeType.fromString(args[2]);
                arena.setGameModeType(mode);
                plugin.getArenaManager().saveArenas();
                msg.send(sender, "admin.mode-set", "arena", arena.getName(), "mode", mode.name());
            }

            case "start" -> {
                if (!checkAdminPerm(sender)) return true;
                ArenaData arena = resolveTargetArena(sender, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                plugin.getGameManager().getOrCreateRoundManager(arena).startMatch(sender instanceof Player p ? p : null);
            }

            case "stop" -> {
                if (!checkAdminPerm(sender)) return true;
                ArenaData arena = resolveTargetArena(sender, args.length >= 2 ? args[1] : null);
                if (arena == null) return true;
                plugin.getGameManager().getOrCreateRoundManager(arena).stopMatch(true);
                msg.send(sender, "admin.force-stopped", "arena", arena.getName());
            }

            case "kick" -> {
                if (!checkAdminPerm(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb kick <nama_player>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    msg.send(sender, "general.player-not-found", "player", msg.escapePlayerInput(args[1]));
                    return true;
                }
                GameManager gm = plugin.getGameManager();
                if (!gm.kickPlayerFromAnyArena(target, false, true)) {
                    sender.sendMessage(mm.deserialize("<red>Pemain tersebut tidak sedang berada di meja mana pun."));
                } else {
                    msg.send(target, "lobby.kicked");
                }
            }

            case "testfx" -> {
                if (!checkAdminPerm(sender)) return true;
                Player admin = requirePlayer(sender);
                if (admin == null) return true;
                if (args.length < 2 || !plugin.getCinematicDirector().runStandaloneTestFX(admin, args[1])) {
                    admin.sendMessage(mm.deserialize("<yellow>Penggunaan: <white>/lb testfx <reveal|roulette|win|classic_blast|slow_motion_burst|chair_knockback|blackout_lights|soul_ascension|confetti_fireworks|golden_rain|floating_crown|orbit_gold_text|liar_king_throne>"));
                    return true;
                }
                msg.send(admin, "admin.testfx-started", "type", args[1].toUpperCase());
            }

            case "reload" -> {
                if (!checkAdminPerm(sender)) return true;
                plugin.reloadAllConfigurations();
                msg.send(sender, "general.reloaded");
            }

            default -> sendHelpMenu(sender);
        }
        return true;
    }

    private ArenaData resolveTargetArena(CommandSender sender, String explicitName) {
        if (explicitName != null && !explicitName.isBlank()) return resolveExistingArena(sender, explicitName);
        if (sender instanceof Player player) {
            RoundManager current = plugin.getGameManager().getPlayerRoundManager(player.getUniqueId());
            if (current != null) return current.getArena();
        }
        ArenaData def = plugin.getArenaManager().getDefaultArena();
        if (def == null) {
            plugin.getMessageManager().send(sender, "general.no-default-arena");
            return null;
        }
        return def;
    }

    private ArenaData resolveExistingArena(CommandSender sender, String name) {
        ArenaData arena = plugin.getArenaManager().getArena(name);
        if (arena == null) {
            plugin.getMessageManager().send(sender, "general.unknown-arena", "arena", plugin.getMessageManager().escapePlayerInput(name));
            return null;
        }
        return arena;
    }

    private boolean checkPlayPerm(CommandSender sender) {
        if (!sender.hasPermission("liarsbar.play")) {
            plugin.getMessageManager().send(sender, "general.no-permission");
            return false;
        }
        return true;
    }

    private boolean checkAdminPerm(CommandSender sender) {
        if (!sender.hasPermission("liarsbar.admin")) {
            plugin.getMessageManager().send(sender, "general.no-permission");
            return false;
        }
        return true;
    }

    private Player requirePlayer(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "general.player-only");
            return null;
        }
        return player;
    }

    private void sendStatsCard(CommandSender viewer, StatEntry st) {
        String safeName = plugin.getMessageManager().escapePlayerInput(st.getLastKnownName().toUpperCase());
        String card = "<dark_gray><st>                                                    </st>\n"
                + " <gradient:#f5af19:#f12711><bold>♠ STATISTIK LIAR'S BAR: " + safeName + " ♠</bold></gradient>\n"
                + " <gray>• Total Kemenangan:</gray> <yellow><bold>" + st.getWins() + "</bold></yellow>\n"
                + " <gray>• Pertandingan / Ronde:</gray> <white>" + st.getGamesPlayed() + " Game</white> <dark_gray>/</dark_gray> <aqua>" + st.getRoundsPlayed() + " Ronde</aqua>\n"
                + " <gray>• Kebohongan Sukses:</gray> <gold>" + st.getLiesSucceeded() + "x</gold>\n"
                + " <gray>• Tuduhan Tepat (Call Liar):</gray> <green>" + st.getAccurateCalls() + "x</green>\n"
                + " <gray>• Selamat dari Russian Roulette:</gray> <aqua>" + st.getRouletteSurvived() + "x</aqua>\n"
                + " <gray>• Total Gugur:</gray> <red>" + st.getEliminations() + "x</red>\n"
                + "<dark_gray><st>                                                    </st>";
        viewer.sendMessage(mm.deserialize(card));
    }

    private void sendRulesGuide(CommandSender viewer) {
        String kSelect = viewer instanceof Player p ? plugin.getKeybindManager().formatPrompt(p, GameAction.PILIH_KARTU) : "[Klik Kanan]";
        String kThrow = viewer instanceof Player p ? plugin.getKeybindManager().formatPrompt(p, GameAction.LEMPAR_KARTU) : "[Slot 8/Shift]";
        String kCall = viewer instanceof Player p ? plugin.getKeybindManager().formatPrompt(p, GameAction.TUDUH_BOHONG) : "[F/Slot 9]";
        String kTrigger = viewer instanceof Player p ? plugin.getKeybindManager().formatPrompt(p, GameAction.TARIK_PELATUK) : "[Klik Kanan/F]";

        String rules = "<dark_gray><st>                                                              </st>\n"
                + " <gradient:#f5af19:#f12711><bold>♠ PANDUAN CARA BERMAIN LIAR'S BAR v2.1.0 ♠</bold></gradient>\n"
                + " <gold>1.</gold> <gray>Setiap ronde dipilih Dealer acak dan Kartu Target (<gold>KING</gold>, <light_purple>QUEEN</light_purple>, atau <red>AS</red>). Semua pemain menerima <white>5 kartu</white>.</gray>\n"
                + " <gold>2.</gold> <gray>Kartu <aqua><bold>JOKER</bold></aqua> adalah <white>Wildcard</white> (selalu jujur untuk target apa pun).</gray>\n"
                + " <gold>3.</gold> <gray>Giliranmu: pilih 1-3 kartu (<yellow>" + kSelect + "</yellow>), lalu lempar (<green>" + kThrow + "</green>). Boleh jujur atau <red>BOHONG</red>!</gray>\n"
                + " <gold>4.</gold> <gray>Pemain tepat setelahmu boleh lanjut lempar ATAU menekan <red><bold>" + kCall + "</bold></red> untuk <red><bold>TUDUH BOHONG!</bold></red></gray>\n"
                + " <gold>5.</gold> <gray>Pihak yang salah mengangkat revolver dan menekan <red><bold>" + kTrigger + "</bold></red> untuk menarik pelatuk!</gray>\n"
                + " <gold>6.</gold> <gray>Atur tombol kontrolmu kapan saja lewat <aqua>/lb keys</aqua>.</gray>\n"
                + "<dark_gray><st>                                                              </st>";
        viewer.sendMessage(mm.deserialize(rules));
    }

    private void sendHelpMenu(CommandSender sender) {
        StringBuilder sb = new StringBuilder();
        sb.append("<dark_gray><st>                                                              </st>\n");
        sb.append(" <gradient:#f5af19:#f12711><bold>♠ LIAR'S BAR: GRAND TABLE v2.1.0 ♠</bold></gradient>\n");
        sb.append(" <yellow>/lb join [arena]</yellow> <dark_gray>—</dark_gray> <gray>Bergabung ke meja permainan</gray>\n");
        sb.append(" <yellow>/lb leave</yellow> <dark_gray>—</dark_gray> <gray>Keluar dari lobi / meja / penonton</gray>\n");
        sb.append(" <yellow>/lb ready</yellow> <dark_gray>—</dark_gray> <gray>Tandai siap bermain di lobi</gray>\n");
        sb.append(" <yellow>/lb keys [reset]</yellow> <dark_gray>—</dark_gray> <gray>Buka GUI pengaturan tombol kontrol</gray>\n");
        sb.append(" <yellow>/lb spectate [arena]</yellow> <dark_gray>—</dark_gray> <gray>Menonton dari balkon bar</gray>\n");
        sb.append(" <yellow>/lb stats [player]</yellow> | <yellow>/lb rules</yellow>\n");

        if (sender.hasPermission("liarsbar.admin")) {
            sb.append("\n <gold><bold>Perintah Admin:</bold></gold>\n");
            sb.append(" <aqua>/lb buildarena <nama> <radius|undo> [standard|grand]</aqua> | <aqua>/lb simulate <pemain> [game]</aqua>\n");
            sb.append(" <aqua>/lb pidato [arena|skip|stop]</aqua> | <aqua>/lb setpodium [arena]</aqua>\n");
            sb.append(" <aqua>/lb create <nama></aqua> | <aqua>/lb delete <nama></aqua> | <aqua>/lb settable</aqua> | <aqua>/lb setlobby</aqua>\n");
            sb.append(" <aqua>/lb setmaxplayers</aqua> | <aqua>/lb setchambers</aqua> | <aqua>/lb settimer</aqua> | <aqua>/lb setmode</aqua>\n");
            sb.append(" <aqua>/lb start [arena]</aqua> | <aqua>/lb stop [arena]</aqua> | <aqua>/lb kick <player></aqua>\n");
            sb.append(" <aqua>/lb testfx <reveal|roulette|win></aqua> | <aqua>/lb reload</aqua>\n");
        }
        sb.append("<dark_gray><st>                                                              </st>");
        sender.sendMessage(mm.deserialize(sb.toString()));
    }
}
