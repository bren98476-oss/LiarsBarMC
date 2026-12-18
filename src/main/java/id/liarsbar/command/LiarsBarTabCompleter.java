package id.liarsbar.command;

import id.liarsbar.core.LiarsBarPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LiarsBarTabCompleter implements TabCompleter {

    private static final List<String> PLAYER_SUBS = List.of("join", "leave", "ready", "keys", "spectate", "stats", "rules");
    private static final List<String> ADMIN_SUBS = List.of(
            "create", "delete", "buildarena", "settable", "setlobby", "setpodium",
            "setmaxplayers", "setchambers", "settimer", "setmode",
            "start", "stop", "kick", "pidato", "simulate", "testfx", "reload"
    );
    private static final List<String> TESTFX_NAMES = List.of(
            "reveal", "roulette", "win",
            "classic_blast", "slow_motion_burst", "chair_knockback", "blackout_lights", "soul_ascension",
            "confetti_fireworks", "golden_rain", "floating_crown", "orbit_gold_text", "liar_king_throne"
    );

    private final LiarsBarPlugin plugin;

    public LiarsBarTabCompleter(LiarsBarPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> pool = new ArrayList<>();
            if (sender.hasPermission("liarsbar.play")) pool.addAll(PLAYER_SUBS);
            if (sender.hasPermission("liarsbar.admin")) pool.addAll(ADMIN_SUBS);
            return filterPrefix(pool, args[0]);
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean isAdmin = sender.hasPermission("liarsbar.admin");

        if (args.length == 2) {
            return switch (sub) {
                case "join", "spectate" -> filterPrefix(new ArrayList<>(plugin.getArenaManager().getArenaNames()), args[1]);
                case "keys" -> filterPrefix(List.of("reset"), args[1]);
                case "stats" -> filterPrefix(getOnlinePlayerNames(), args[1]);
                case "simulate" -> isAdmin ? filterPrefix(List.of("4", "8", "16", "24", "32", "40"), args[1]) : List.of();
                case "pidato" -> {
                    if (!isAdmin) yield List.of();
                    List<String> opts = new ArrayList<>(List.of("skip", "stop"));
                    opts.addAll(plugin.getArenaManager().getArenaNames());
                    yield filterPrefix(opts, args[1]);
                }
                case "delete", "buildarena", "settable", "setlobby", "setpodium", "setmaxplayers",
                     "setchambers", "settimer", "setmode", "start", "stop" ->
                        isAdmin ? filterPrefix(new ArrayList<>(plugin.getArenaManager().getArenaNames()), args[1]) : List.of();
                case "create" -> isAdmin ? filterPrefix(List.of("grandtable", "vipbar", "turbomeja"), args[1]) : List.of();
                case "kick" -> isAdmin ? filterPrefix(getOnlinePlayerNames(), args[1]) : List.of();
                case "testfx" -> isAdmin ? filterPrefix(TESTFX_NAMES, args[1]) : List.of();
                default -> List.of();
            };
        }

        if (args.length == 3 && isAdmin) {
            return switch (sub) {
                case "buildarena" -> filterPrefix(List.of("6", "8", "10", "12", "undo"), args[2]);
                case "setmaxplayers" -> filterPrefix(List.of("8", "16", "24", "32", "40"), args[2]);
                case "setchambers" -> filterPrefix(List.of("6", "3", "4", "2"), args[2]);
                case "settimer" -> filterPrefix(List.of("0", "12", "15", "20", "25"), args[2]);
                case "setmode" -> filterPrefix(List.of("NORMAL", "TURBO"), args[2]);
                case "simulate" -> filterPrefix(List.of("200", "500", "1000"), args[2]);
                default -> List.of();
            };
        }

        if (args.length == 4 && isAdmin) {
            if ("buildarena".equals(sub)) return filterPrefix(List.of("standard", "grand"), args[3]);
            if ("simulate".equals(sub)) return filterPrefix(List.of("NORMAL", "TURBO"), args[3]);
        }

        return List.of();
    }

    private List<String> getOnlinePlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    private List<String> filterPrefix(List<String> candidates, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String c : candidates) {
            if (c.toLowerCase(Locale.ROOT).startsWith(lower)) matches.add(c);
        }
        return matches;
    }
}
