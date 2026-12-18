package id.liarsbar.arena;

import id.liarsbar.arena.TableSeatLayout.TableShape;
import id.liarsbar.core.EntityCleanupUtil;
import id.liarsbar.core.LiarsBarPlugin;
import id.liarsbar.game.CardType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Fase 3.1 — Generator Kompleks Liar's Bar v2.1.0 bertahap per tick (anti-freeze 20 TPS) dengan backup undo ke DISK:
 * - Preset "standard" (meja sedang, 2-20 pemain) dan "grand" (meja oktagon/oval raksasa 30-40 pemain, lampu gantung besar, balkon luas).
 * - Kompleks penuh:
 *   1. Ruang Bermain Liar's Bar (Bar Counter, Rak Botol, Chandelier, Grand Table, Balkon Penonton).
 *   2. Lorong Penghubung berkarpet merah menuju Ruang Bermain.
 *   3. Sayap Selatan Kompleks: Lobi Utama, CAFE (Barista + Papan Menu), ARCADE (Deretan Mesin Arcade + Neon Sign), dan TOKO (Rak Toko + Poster).
 *   4. Sayap Timur: AULA PIDATO (Panggung + Podium Owner + Deretan Kursi Audiens yang dapat diduduki + Meja Demo Simulasi).
 * - Dekorasi custom ItemDisplay (neon_sign, arcade_machine, cafe_menu, bar_bottle, bar_poster, shop_shelf, table_cloth, table_lamp).
 */
public class VenueBuilder {

    public record BuildResult(
            Location tableSurfaceCenter,
            Location lobbySpawn,
            Location podiumLocation,
            Location demoTableCenter,
            Location corridorEntry,
            List<Location> complexSpawns,
            List<Location> auditoriumSeats,
            BoundingBox roomBoundary,
            String preset,
            int blocksModified
    ) {}

    private record BlockPlacement(int x, int y, int z, BlockData data) {}
    private record DecorPlacement(Location loc, String modelKey, int cmdId, String label, float scale, float yawDeg) {}

    private final LiarsBarPlugin plugin;
    private final File undoFolder;
    private final Map<String, BukkitTask> activeBuildTasks = new ConcurrentHashMap<>();

    public VenueBuilder(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        this.undoFolder = new File(plugin.getDataFolder(), "undo");
        if (!undoFolder.exists()) undoFolder.mkdirs();
    }

    public boolean hasUndoSnapshot(String arenaName) {
        return new File(undoFolder, arenaName.toLowerCase() + ".yml").exists();
    }

    public boolean isBuilding(String arenaName) {
        return activeBuildTasks.containsKey(arenaName.toLowerCase());
    }

    /**
     * Memulihkan blok asli dari disk secara bertahap per tick (atau sinkron saat delete arena).
     */
    public void restoreVenueBatched(String arenaName, Consumer<Integer> onComplete) {
        cancelBuildTask(arenaName);
        EntityCleanupUtil.purgeArenaEntities(plugin, arenaName + "_decor");

        File undoFile = new File(undoFolder, arenaName.toLowerCase() + ".yml");
        if (!undoFile.exists()) {
            if (onComplete != null) onComplete.accept(-1);
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(undoFile);
        String worldName = yaml.getString("world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) {
            if (onComplete != null) onComplete.accept(-1);
            return;
        }

        List<String> entries = yaml.getStringList("blocks");
        int total = entries.size();
        int batchLimit = plugin.getConfigManager().getVenueBuildBlocksPerTick();
        final int[] cursor = {total - 1};
        final int[] restored = {0};

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int processed = 0;
            while (cursor[0] >= 0 && processed < batchLimit) {
                String line = entries.get(cursor[0]--);
                String[] parts = line.split("\\|", 4);
                if (parts.length == 4) {
                    try {
                        int x = Integer.parseInt(parts[0]);
                        int y = Integer.parseInt(parts[1]);
                        int z = Integer.parseInt(parts[2]);
                        world.getBlockAt(x, y, z).setBlockData(Bukkit.createBlockData(parts[3]), false);
                        restored[0]++;
                    } catch (Exception ignored) {}
                }
                processed++;
            }
            if (cursor[0] < 0) {
                cancelBuildTask(arenaName);
                undoFile.delete();
                if (onComplete != null) onComplete.accept(restored[0]);
            }
        }, 1L, 1L);
        activeBuildTasks.put(arenaName.toLowerCase(), task);
    }

    public int restoreVenueSync(String arenaName) {
        cancelBuildTask(arenaName);
        EntityCleanupUtil.purgeArenaEntities(plugin, arenaName + "_decor");
        File undoFile = new File(undoFolder, arenaName.toLowerCase() + ".yml");
        if (!undoFile.exists()) return -1;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(undoFile);
        String worldName = yaml.getString("world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) return -1;

        List<String> entries = yaml.getStringList("blocks");
        int restored = 0;
        for (int i = entries.size() - 1; i >= 0; i--) {
            String[] parts = entries.get(i).split("\\|", 4);
            if (parts.length < 4) continue;
            try {
                world.getBlockAt(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]))
                        .setBlockData(Bukkit.createBlockData(parts[3]), false);
                restored++;
            } catch (Exception ignored) {}
        }
        undoFile.delete();
        return restored;
    }

    /**
     * Membangun kompleks Liar's Bar secara bertahap per tick agar tidak membekukan server.
     */
    public void buildBarVenueBatched(
            String arenaName,
            Location origin,
            double tableRadius,
            TableShape requestedShape,
            String rawPreset,
            Consumer<BuildResult> onComplete
    ) {
        World world = origin.getWorld();
        if (world == null) throw new IllegalArgumentException("World tidak valid.");
        cancelBuildTask(arenaName);

        if (hasUndoSnapshot(arenaName)) {
            restoreVenueSync(arenaName);
        }

        String preset = "grand".equalsIgnoreCase(rawPreset) ? "grand" : "standard";
        boolean isGrand = "grand".equals(preset);
        double clampedRadius = isGrand
                ? Math.max(8.5, Math.min(13.0, tableRadius))
                : Math.max(3.0, Math.min(8.5, tableRadius));
        TableShape shape = isGrand && requestedShape == TableShape.CIRCLE ? TableShape.OCTAGON : requestedShape;

        int cx = origin.getBlockX();
        int floorY = origin.getBlockY() - 1;
        int cz = origin.getBlockZ();

        int rxTable = (int) Math.ceil(TableSeatLayout.getRadiusX(clampedRadius, shape));
        int rzTable = (int) Math.ceil(TableSeatLayout.getRadiusZ(clampedRadius, shape));

        // 1. Dimensi Ruang Bermain Utama (Utara/Tengah)
        int mainHalfX = rxTable + (isGrand ? 10 : 8);
        int mainHalfZ = rzTable + (isGrand ? 10 : 8);
        int ceilingH = isGrand ? 10 : 8;

        int mainMinX = cx - mainHalfX;
        int mainMaxX = cx + mainHalfX;
        int mainMinZ = cz - mainHalfZ;
        int mainMaxZ = cz + mainHalfZ;

        // 2. Lorong Penghubung (Selatan: mainMaxZ .. mainMaxZ + 6)
        int corrStartZ = mainMaxZ;
        int corrEndZ = mainMaxZ + 6;

        // 3. Sayap Kompleks Sosial (Selatan Lorong: Lobi Tengah, CAFE Barat, ARCADE Timur, TOKO Tenggara)
        int hubMinZ = corrEndZ;
        int hubMaxZ = corrEndZ + 12;
        int hubMinX = cx - 15;
        int hubMaxX = cx + 15;

        // 4. Sayap AULA PIDATO (Timur Ruang Bermain: mainMaxX .. mainMaxX + 16)
        int audiMinX = mainMaxX;
        int audiMaxX = mainMaxX + 16;
        int audiMinZ = cz - 9;
        int audiMaxZ = cz + 9;

        int globalMinX = Math.min(mainMinX, hubMinX);
        int globalMaxX = Math.max(mainMaxX, Math.max(hubMaxX, audiMaxX));
        int globalMinZ = Math.min(mainMinZ, audiMinZ);
        int globalMaxZ = Math.max(hubMaxZ, audiMaxZ);
        int maxY = floorY + ceilingH;

        List<BlockPlacement> plan = new ArrayList<>(12000);
        List<DecorPlacement> decors = new ArrayList<>();

        // --- A. RUANG BERMAIN LIAR'S BAR ---
        planRoomShell(plan, mainMinX, mainMaxX, floorY, maxY, mainMinZ, mainMaxZ, cx, cz, true);
        planBalcony(plan, mainMinX, mainMaxX, floorY + (isGrand ? 5 : 4), mainMinZ, mainMaxZ, isGrand ? 3 : 2);
        planBarCounter(plan, decors, world, cx, floorY, mainMinZ + 1, Math.min(9, mainHalfX - 4));
        planGrandTable(plan, decors, world, cx, floorY, cz, clampedRadius, rxTable, rzTable, shape);
        planChandelier(plan, cx, maxY, cz, isGrand ? 4 : Math.min(3, Math.max(1, rxTable / 3)));

        // --- B. LORONG PENGHUBUNG (Corridor) ---
        planRoomShell(plan, cx - 3, cx + 3, floorY, floorY + 5, corrStartZ, corrEndZ, cx, (corrStartZ + corrEndZ) / 2, false);
        // Bukaan pintu utara & selatan lorong
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int y = floorY + 1; y <= floorY + 4; y++) {
                plan.add(new BlockPlacement(x, y, corrStartZ, Material.AIR.createBlockData()));
                plan.add(new BlockPlacement(x, y, corrEndZ, Material.AIR.createBlockData()));
            }
            for (int z = corrStartZ; z <= corrEndZ; z++) {
                if (Math.abs(x - cx) <= 1) {
                    plan.add(new BlockPlacement(x, floorY + 1, z, Material.RED_CARPET.createBlockData()));
                }
            }
        }
        // Neon Sign di pintu masuk lorong
        decors.add(new DecorPlacement(new Location(world, cx + 0.5, floorY + 4.3, corrEndZ - 0.3), "neon_sign", 1041, "Liar's Bar Neon", 1.8f, 0f));

        // --- C. KOMPLEKS SOSIAL: LOBI, CAFE (Barat), ARCADE (Timur), TOKO (Tenggara) ---
        planRoomShell(plan, hubMinX, hubMaxX, floorY, floorY + 6, hubMinZ, hubMaxZ, cx, (hubMinZ + hubMaxZ) / 2, false);
        // Bukaan pintu menuju lorong tetap terbuka
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int y = floorY + 1; y <= floorY + 4; y++) {
                plan.add(new BlockPlacement(x, y, hubMinZ, Material.AIR.createBlockData()));
            }
        }
        planCafeZone(plan, decors, world, hubMinX + 2, floorY, hubMinZ + 2, hubMaxZ - 2);
        planArcadeZone(plan, decors, world, hubMaxX - 5, floorY, hubMinZ + 2, hubMinZ + 7);
        planShopZone(plan, decors, world, hubMaxX - 5, floorY, hubMinZ + 8, hubMaxZ - 2);

        // --- D. AULA PIDATO (Timur Ruang Bermain) ---
        planRoomShell(plan, audiMinX, audiMaxX, floorY, floorY + 7, audiMinZ, audiMaxZ, (audiMinX + audiMaxX) / 2, cz, false);
        // Pintu penghubung Ruang Bermain <-> Aula Pidato
        for (int z = cz - 2; z <= cz + 2; z++) {
            for (int y = floorY + 1; y <= floorY + 4; y++) {
                plan.add(new BlockPlacement(audiMinX, y, z, Material.AIR.createBlockData()));
            }
        }
        List<Location> audiSeats = planSpeechAuditorium(plan, decors, world, audiMinX, audiMaxX, floorY, cz);

        // Titik penting ArenaData
        Location tableSurfaceCenter = new Location(world, cx + 0.5, floorY + 2.07, cz + 0.5);
        Location lobbySpawn = new Location(world, cx + 0.5, floorY + 1.0, hubMinZ + 5.5, 180.0f, 0.0f);
        Location corridorEntry = new Location(world, cx + 0.5, floorY + 1.0, corrEndZ - 0.5, 180.0f, 0.0f);
        Location podiumLoc = new Location(world, audiMaxX - 2.5, floorY + 2.0, cz + 0.5, 90.0f, 0.0f);
        Location demoTableCenter = new Location(world, audiMaxX - 5.5, floorY + 2.07, cz + 0.5);

        List<Location> complexSpawns = List.of(
                new Location(world, hubMinX + 4.5, floorY + 1.0, hubMinZ + 6.0, -90.0f, 0.0f), // CAFE
                new Location(world, hubMaxX - 3.5, floorY + 1.0, hubMinZ + 4.5, 90.0f, 0.0f),  // ARCADE
                new Location(world, hubMaxX - 3.5, floorY + 1.0, hubMaxZ - 3.5, 120.0f, 0.0f), // TOKO
                lobbySpawn.clone()                                                             // LOBI
        );

        BoundingBox roomBoundary = new BoundingBox(globalMinX, floorY, globalMinZ, globalMaxX + 1, maxY + 1, globalMaxZ + 1);

        // Simpan snapshot blok asli yang hanya benar-benar disentuh ke DISK sebelum penempatan
        saveUndoSnapshotFromPlan(arenaName, world, plan);

        int batchLimit = plugin.getConfigManager().getVenueBuildBlocksPerTick();
        final int[] idx = {0};

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int done = 0;
            while (idx[0] < plan.size() && done < batchLimit) {
                BlockPlacement bp = plan.get(idx[0]++);
                world.getBlockAt(bp.x(), bp.y(), bp.z()).setBlockData(bp.data(), false);
                done++;
            }
            if (idx[0] >= plan.size()) {
                cancelBuildTask(arenaName);
                spawnVenueDecorDisplays(arenaName, decors);
                BuildResult result = new BuildResult(
                        tableSurfaceCenter, lobbySpawn, podiumLoc, demoTableCenter, corridorEntry,
                        complexSpawns, audiSeats, roomBoundary, preset, plan.size()
                );
                if (onComplete != null) onComplete.accept(result);
            }
        }, 1L, 1L);
        activeBuildTasks.put(arenaName.toLowerCase(), task);
    }

    private void spawnVenueDecorDisplays(String arenaName, List<DecorPlacement> decors) {
        String decorOwner = arenaName.toLowerCase() + "_decor";
        EntityCleanupUtil.purgeArenaEntities(plugin, decorOwner);
        for (DecorPlacement dp : decors) {
            World w = dp.loc().getWorld();
            if (w == null) continue;
            ItemDisplay disp = w.spawn(dp.loc(), ItemDisplay.class, d -> {
                d.setItemStack(CardType.createDecorItem(dp.modelKey(), dp.cmdId(), dp.label()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(0.75f);
                d.setTransformation(new Transformation(
                        new Vector3f(),
                        new Quaternionf().rotateY((float) Math.toRadians(dp.yawDeg())),
                        new Vector3f(dp.scale(), dp.scale(), dp.scale()),
                        new Quaternionf()
                ));
            });
            EntityCleanupUtil.markTemporary(plugin, disp, decorOwner);
        }
    }

    private void planRoomShell(List<BlockPlacement> plan, int minX, int maxX, int floorY, int maxY, int minZ, int maxZ, int cx, int cz, boolean luxury) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean wallX = (x == minX || x == maxX);
                boolean wallZ = (z == minZ || z == maxZ);
                boolean perimeter = wallX || wallZ;
                boolean corner = wallX && wallZ;

                Material floorMat = perimeter ? Material.POLISHED_DEEPSLATE
                        : (((x + z) & 1) == 0 ? Material.DEEPSLATE_TILES : Material.POLISHED_BLACKSTONE_BRICKS);
                plan.add(new BlockPlacement(x, floorY, z, floorMat.createBlockData()));

                for (int y = floorY + 1; y < maxY; y++) {
                    if (perimeter) {
                        int relY = y - floorY;
                        boolean pillar = corner || ((x - minX) % 6 == 0 && wallZ) || ((z - minZ) % 6 == 0 && wallX);
                        Material wallMat = pillar ? Material.STRIPPED_DARK_OAK_LOG
                                : (relY == 1 || relY == 4 ? Material.POLISHED_BLACKSTONE_BRICKS
                                : (luxury && relY == 2 && ((x + z) % 4 == 0) ? Material.RED_CONCRETE : Material.DARK_OAK_PLANKS));
                        plan.add(new BlockPlacement(x, y, z, wallMat.createBlockData()));
                    } else {
                        plan.add(new BlockPlacement(x, y, z, Material.AIR.createBlockData()));
                    }
                }

                Material roofMat = ((x - cx) % 5 == 0 || (z - cz) % 5 == 0)
                        ? Material.STRIPPED_DARK_OAK_WOOD : Material.DEEPSLATE_TILES;
                plan.add(new BlockPlacement(x, maxY, z, roofMat.createBlockData()));
            }
        }
    }

    private void planBalcony(List<BlockPlacement> plan, int minX, int maxX, int balconyY, int minZ, int maxZ, int width) {
        for (int x = minX + 1; x <= maxX - 1; x++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                int dist = Math.min(Math.min(x - (minX + 1), (maxX - 1) - x), Math.min(z - (minZ + 1), (maxZ - 1) - z));
                if (dist < width) {
                    Slab top = (Slab) Bukkit.createBlockData(Material.DARK_OAK_SLAB);
                    top.setType(Slab.Type.TOP);
                    plan.add(new BlockPlacement(x, balconyY, z, top));
                } else if (dist == width) {
                    Slab trim = (Slab) Bukkit.createBlockData(Material.POLISHED_BLACKSTONE_SLAB);
                    trim.setType(Slab.Type.TOP);
                    plan.add(new BlockPlacement(x, balconyY, z, trim));
                    plan.add(new BlockPlacement(x, balconyY + 1, z, Material.DARK_OAK_FENCE.createBlockData()));
                    if ((x + z) % 5 == 0) {
                        plan.add(new BlockPlacement(x, balconyY + 2, z, lanternData(false, Material.LANTERN)));
                    }
                }
            }
        }
    }

    private void planBarCounter(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int cx, int floorY, int backZ, int halfSpan) {
        int counterZ = backZ + 2;
        for (int x = cx - halfSpan; x <= cx + halfSpan; x++) {
            plan.add(new BlockPlacement(x, floorY + 1, backZ, (((x & 1) == 0) ? Material.BARREL : Material.DARK_OAK_PLANKS).createBlockData()));
            plan.add(new BlockPlacement(x, floorY + 2, backZ, Material.DARK_OAK_SHELF.createBlockData()));
            plan.add(new BlockPlacement(x, floorY + 3, backZ, Material.DARK_OAK_SHELF.createBlockData()));
            plan.add(new BlockPlacement(x, floorY + 1, counterZ, Material.POLISHED_BLACKSTONE.createBlockData()));

            TrapDoor td = (TrapDoor) Bukkit.createBlockData(Material.DARK_OAK_TRAPDOOR);
            td.setFacing(BlockFace.SOUTH);
            td.setOpen(true);
            plan.add(new BlockPlacement(x, floorY + 1, counterZ + 1, td));
            plan.add(new BlockPlacement(x, floorY, backZ + 1, Material.SPRUCE_PLANKS.createBlockData()));

            if (x == cx - halfSpan + 1 || x == cx + halfSpan - 1) {
                plan.add(new BlockPlacement(x, floorY + 2, counterZ, lanternData(false, Material.LANTERN)));
            } else if ((x - cx) % 3 == 0) {
                decors.add(new DecorPlacement(new Location(w, x + 0.5, floorY + 2.35, counterZ + 0.5), "bar_bottle", 1044, "Bar Bottle", 0.55f, 0f));
            }
        }
        decors.add(new DecorPlacement(new Location(w, cx + 0.5, floorY + 3.8, backZ + 0.6), "bar_poster", 1045, "Noir Poster", 1.3f, 0f));
    }

    private void planGrandTable(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int cx, int floorY, int cz, double r, int rx, int rz, TableShape shape) {
        int tableY = floorY + 1;
        int carpetY = floorY + 2;
        double ringOuter = r + 2.2;
        for (int x = cx - rx - 3; x <= cx + rx + 3; x++) {
            for (int z = cz - rz - 3; z <= cz + rz + 3; z++) {
                double dx = (x + 0.5) - (cx + 0.5);
                double dz = (z + 0.5) - (cz + 0.5);
                if (TableSeatLayout.isInsideTableSurface(dx, dz, r, shape)) {
                    boolean innerCore = TableSeatLayout.isInsideTableSurface(dx, dz, Math.max(1.2, r * 0.45), shape);
                    boolean innerFelt = TableSeatLayout.isInsideTableSurface(dx, dz, Math.max(1.6, r - 0.85), shape);
                    if (((x - cx) % 3 == 0) && ((z - cz) % 3 == 0)) {
                        plan.add(new BlockPlacement(x, floorY, z, Material.SHROOMLIGHT.createBlockData()));
                        Slab top = (Slab) Bukkit.createBlockData(Material.DARK_OAK_SLAB);
                        top.setType(Slab.Type.TOP);
                        plan.add(new BlockPlacement(x, tableY, z, top));
                    } else if (!innerFelt) {
                        plan.add(new BlockPlacement(x, tableY, z, Material.STRIPPED_DARK_OAK_WOOD.createBlockData()));
                    } else {
                        Slab top = (Slab) Bukkit.createBlockData(Material.DARK_OAK_SLAB);
                        top.setType(Slab.Type.TOP);
                        plan.add(new BlockPlacement(x, tableY, z, top));
                    }
                    if (innerCore) plan.add(new BlockPlacement(x, carpetY, z, Material.RED_CARPET.createBlockData()));
                    else if (innerFelt) plan.add(new BlockPlacement(x, carpetY, z, Material.GREEN_CARPET.createBlockData()));
                } else if (TableSeatLayout.isInsideTableSurface(dx, dz, ringOuter, shape)
                        && !TableSeatLayout.isInsideTableSurface(dx, dz, r + 0.8, shape)) {
                    plan.add(new BlockPlacement(x, floorY, z, Material.RED_WOOL.createBlockData()));
                }
            }
        }
        // Ornamen taplak tengah (table_cloth)
        decors.add(new DecorPlacement(new Location(w, cx + 0.5, floorY + 2.09, cz + 0.5), "table_cloth", 1043, "Taplak Emas", 1.2f, 0f));
    }

    private void planChandelier(List<BlockPlacement> plan, int cx, int ceilingY, int cz, int armSpan) {
        plan.add(new BlockPlacement(cx, ceilingY - 1, cz, Material.IRON_CHAIN.createBlockData()));
        plan.add(new BlockPlacement(cx, ceilingY - 2, cz, Material.IRON_CHAIN.createBlockData()));
        plan.add(new BlockPlacement(cx, ceilingY - 3, cz, Material.SHROOMLIGHT.createBlockData()));
        int armY = ceilingY - 3;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            for (int step = 1; step <= armSpan; step++) {
                int lx = cx + d[0] * step;
                int lz = cz + d[1] * step;
                plan.add(new BlockPlacement(lx, armY, lz, Material.DARK_OAK_FENCE.createBlockData()));
                if (step == armSpan || (armSpan >= 3 && step == 2)) {
                    plan.add(new BlockPlacement(lx, armY - 1, lz, lanternData(true, Material.LANTERN)));
                }
            }
        }
        plan.add(new BlockPlacement(cx, armY - 1, cz, lanternData(true, Material.WAXED_COPPER_LANTERN)));
    }

    private void planCafeZone(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int minX, int floorY, int minZ, int maxZ) {
        // Konter Cafe + 2 meja bundar kopi
        for (int z = minZ + 1; z <= maxZ - 1; z++) {
            plan.add(new BlockPlacement(minX, floorY + 1, z, Material.SPRUCE_PLANKS.createBlockData()));
            if (z % 3 == 0) plan.add(new BlockPlacement(minX, floorY + 2, z, lanternData(false, Material.LANTERN)));
        }
        plan.add(new BlockPlacement(minX + 3, floorY + 1, minZ + 3, Material.DARK_OAK_FENCE.createBlockData()));
        plan.add(new BlockPlacement(minX + 3, floorY + 2, minZ + 3, Material.BROWN_CARPET.createBlockData()));
        plan.add(new BlockPlacement(minX + 3, floorY + 1, maxZ - 3, Material.DARK_OAK_FENCE.createBlockData()));
        plan.add(new BlockPlacement(minX + 3, floorY + 2, maxZ - 3, Material.BROWN_CARPET.createBlockData()));
        decors.add(new DecorPlacement(new Location(w, minX + 0.6, floorY + 3.2, (minZ + maxZ) * 0.5), "cafe_menu", 1046, "Menu Cafe", 1.25f, 90f));
    }

    private void planArcadeZone(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int startX, int floorY, int minZ, int maxZ) {
        for (int z = minZ; z <= maxZ; z += 2) {
            plan.add(new BlockPlacement(startX + 3, floorY + 1, z, Material.BLACK_CONCRETE.createBlockData()));
            plan.add(new BlockPlacement(startX + 3, floorY + 2, z, Material.MAGENTA_GLAZED_TERRACOTTA.createBlockData()));
            decors.add(new DecorPlacement(new Location(w, startX + 2.4, floorY + 1.85, z + 0.5), "arcade_machine", 1042, "Mesin Arcade", 1.15f, -90f));
        }
        decors.add(new DecorPlacement(new Location(w, startX + 2.6, floorY + 4.1, (minZ + maxZ) * 0.5), "neon_sign", 1041, "Arcade Neon", 1.4f, -90f));
    }

    private void planShopZone(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int startX, int floorY, int minZ, int maxZ) {
        for (int z = minZ; z <= maxZ; z++) {
            plan.add(new BlockPlacement(startX + 3, floorY + 1, z, Material.BARREL.createBlockData()));
            plan.add(new BlockPlacement(startX + 3, floorY + 2, z, Material.DARK_OAK_SHELF.createBlockData()));
        }
        decors.add(new DecorPlacement(new Location(w, startX + 2.4, floorY + 2.4, (minZ + maxZ) * 0.5), "shop_shelf", 1047, "Rak Toko", 1.25f, -90f));
    }

    private List<Location> planSpeechAuditorium(List<BlockPlacement> plan, List<DecorPlacement> decors, World w, int minX, int maxX, int floorY, int cz) {
        // Panggung tinggi di sisi Timur (maxX - 4 .. maxX - 1)
        for (int x = maxX - 4; x <= maxX - 1; x++) {
            for (int z = cz - 5; z <= cz + 5; z++) {
                plan.add(new BlockPlacement(x, floorY + 1, z, Material.DARK_OAK_PLANKS.createBlockData()));
            }
        }
        // Podium Owner di depan panggung
        plan.add(new BlockPlacement(maxX - 3, floorY + 2, cz, Material.LECTERN.createBlockData()));
        // Meja demo kecil tepat di depan panggung (maxX - 6, cz)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                plan.add(new BlockPlacement(maxX - 6 + dx, floorY + 1, cz + dz, Material.DARK_OAK_PLANKS.createBlockData()));
                plan.add(new BlockPlacement(maxX - 6 + dx, floorY + 2, cz + dz, Material.RED_CARPET.createBlockData()));
            }
        }
        // Deretan kursi audiens menghadap ke panggung (East / -90 yaw)
        List<Location> seats = new ArrayList<>();
        for (int row = 0; row < 4; row++) {
            int seatX = minX + 3 + (row * 2);
            for (int dz = -5; dz <= 5; dz += 2) {
                Stairs chair = (Stairs) Bukkit.createBlockData(Material.DARK_OAK_STAIRS);
                chair.setFacing(BlockFace.WEST);
                chair.setHalf(Bisected.Half.BOTTOM);
                plan.add(new BlockPlacement(seatX, floorY + 1, cz + dz, chair));
                seats.add(new Location(w, seatX + 0.5, floorY + 1.0, cz + dz + 0.5, -90.0f, 0.0f));
            }
        }
        decors.add(new DecorPlacement(new Location(w, maxX - 1.5, floorY + 4.4, cz + 0.5), "neon_sign", 1041, "Aula Pidato", 1.7f, -90f));
        return seats;
    }

    private BlockData lanternData(boolean hanging, Material mat) {
        BlockData bd = Bukkit.createBlockData(mat);
        if (bd instanceof Lantern l) l.setHanging(hanging);
        return bd;
    }

    private void saveUndoSnapshotFromPlan(String arenaName, World world, List<BlockPlacement> plan) {
        // Rekam blok unik pertama sebelum diubah ke file disk undo/<arena>.yml
        Map<String, String> uniqueOriginal = new java.util.LinkedHashMap<>();
        for (BlockPlacement bp : plan) {
            String key = bp.x() + "|" + bp.y() + "|" + bp.z();
            if (!uniqueOriginal.containsKey(key)) {
                Block b = world.getBlockAt(bp.x(), bp.y(), bp.z());
                uniqueOriginal.put(key, key + "|" + b.getBlockData().getAsString());
            }
        }
        File undoFile = new File(undoFolder, arenaName.toLowerCase() + ".yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("world", world.getName());
        yaml.set("blocks", new ArrayList<>(uniqueOriginal.values()));
        try {
            yaml.save(undoFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Gagal menyimpan snapshot undo disk untuk " + arenaName, e);
        }
    }

    private void cancelBuildTask(String arenaName) {
        BukkitTask prev = activeBuildTasks.remove(arenaName.toLowerCase());
        if (prev != null) prev.cancel();
    }

    public void shutdown() {
        for (BukkitTask t : activeBuildTasks.values()) t.cancel();
        activeBuildTasks.clear();
    }
}
