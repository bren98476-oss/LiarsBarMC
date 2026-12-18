package id.liarsbar.arena;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

public final class TableSeatLayout {

    public enum TableShape {
        CIRCLE,
        OVAL,
        OCTAGON;

        public static TableShape fromString(String value) {
            if (value == null) return OVAL;
            for (TableShape s : values()) {
                if (s.name().equalsIgnoreCase(value.trim())) return s;
            }
            return OVAL;
        }
    }

    public record SeatPosition(
            int seatIndex,
            Location seatMountLocation,
            Location playerHeadLocation,
            Location tallyDisplayLocation,
            Location glassPropLocation,
            Location revolverRestLocation,
            Location privateCardBaseLocation,
            Location miniHologramLocation,
            Location spotlightLocation,
            float yawToCenter
    ) {}

    private TableSeatLayout() {}

    public static double resolveEffectiveRadius(double customRadius, int playerCount) {
        if (customRadius > 1.5) {
            double minNeeded = Math.max(2.6, (playerCount * 0.92) / (2.0 * Math.PI));
            return Math.max(customRadius, minNeeded);
        }
        if (playerCount <= 8) return 3.0;
        else if (playerCount <= 16) return 5.5;
        else if (playerCount <= 24) return 8.0;
        else return 10.5;
    }

    public static double getRadiusX(double baseRadius, TableShape shape) {
        return shape == TableShape.OVAL ? baseRadius * 1.28 : baseRadius;
    }

    public static double getRadiusZ(double baseRadius, TableShape shape) {
        return shape == TableShape.OVAL ? baseRadius * 0.88 : baseRadius;
    }

    public static boolean isInsideTableSurface(double dx, double dz, double baseRadius, TableShape shape) {
        return switch (shape) {
            case CIRCLE -> (dx * dx + dz * dz) <= (baseRadius * baseRadius);
            case OVAL -> {
                double rx = getRadiusX(baseRadius, shape);
                double rz = getRadiusZ(baseRadius, shape);
                yield ((dx * dx) / (rx * rx)) + ((dz * dz) / (rz * rz)) <= 1.0;
            }
            case OCTAGON -> {
                double ax = Math.abs(dx);
                double az = Math.abs(dz);
                double diag = baseRadius * 1.41421356 * 0.96;
                yield ax <= baseRadius && az <= baseRadius && (ax + az) <= diag;
            }
        };
    }

    public static List<SeatPosition> computeSeats(Location tableSurfaceCenter, int playerCount, double customRadius, TableShape shape) {
        List<SeatPosition> seats = new ArrayList<>(Math.max(2, playerCount));
        World world = tableSurfaceCenter.getWorld();
        if (world == null || playerCount <= 0) return seats;

        double baseRadius = resolveEffectiveRadius(customRadius, playerCount);
        double seatGapFromRim = 0.85;

        for (int i = 0; i < playerCount; i++) {
            double theta = (2.0 * Math.PI * i) / playerCount;
            double[] rimOffset = computeRimPoint(theta, baseRadius, shape);
            double rimX = rimOffset[0];
            double rimZ = rimOffset[1];

            double rimDist = Math.max(0.001, Math.hypot(rimX, rimZ));
            double dirOutX = rimX / rimDist;
            double dirOutZ = rimZ / rimDist;

            double seatX = tableSurfaceCenter.getX() + rimX + (dirOutX * seatGapFromRim);
            double seatZ = tableSurfaceCenter.getZ() + rimZ + (dirOutZ * seatGapFromRim);
            double seatMountY = tableSurfaceCenter.getY() - 0.55;

            Vector lookToCenter = new Vector(
                    tableSurfaceCenter.getX() - seatX,
                    0.0,
                    tableSurfaceCenter.getZ() - seatZ
            );
            if (lookToCenter.lengthSquared() < 1.0E-5) lookToCenter = new Vector(0, 0, 1);

            Location seatMountLoc = new Location(world, seatX, seatMountY, seatZ);
            seatMountLoc.setDirection(lookToCenter);
            float yawToCenter = seatMountLoc.getYaw();

            Location headLoc = new Location(world, seatX, tableSurfaceCenter.getY() + 0.95, seatZ, yawToCenter, 10.0f);

            double inX = -dirOutX;
            double inZ = -dirOutZ;
            double rightX = -inZ;
            double rightZ = inX;

            Location tallyLoc = new Location(
                    world,
                    tableSurfaceCenter.getX() + rimX + (inX * 0.52) - (rightX * 0.24),
                    tableSurfaceCenter.getY() + 0.03,
                    tableSurfaceCenter.getZ() + rimZ + (inZ * 0.52) - (rightZ * 0.24),
                    yawToCenter + 180.0f,
                    0.0f
            );

            Location glassLoc = new Location(
                    world,
                    tableSurfaceCenter.getX() + rimX + (inX * 0.54) + (rightX * 0.34),
                    tableSurfaceCenter.getY() + 0.14,
                    tableSurfaceCenter.getZ() + rimZ + (inZ * 0.54) + (rightZ * 0.34),
                    yawToCenter,
                    0.0f
            );

            // Revolver 3D diletakkan di atas meja di sisi kanan depan setiap kursi
            Location revolverRestLoc = new Location(
                    world,
                    tableSurfaceCenter.getX() + rimX + (inX * 0.36) + (rightX * 0.16),
                    tableSurfaceCenter.getY() + 0.05,
                    tableSurfaceCenter.getZ() + rimZ + (inZ * 0.36) + (rightZ * 0.16),
                    yawToCenter + 25.0f,
                    0.0f
            );

            // Titik dasar display kartu pribadi (tepat di pinggir depan pemain, menghadap pemilik)
            Location privateCardLoc = new Location(
                    world,
                    tableSurfaceCenter.getX() + rimX + (inX * 0.22),
                    tableSurfaceCenter.getY() + 0.20,
                    tableSurfaceCenter.getZ() + rimZ + (inZ * 0.22),
                    yawToCenter + 180.0f,
                    -22.0f
            );

            Location miniHoloLoc = new Location(world, seatX, tableSurfaceCenter.getY() + 1.65, seatZ);
            Location spotlightLoc = new Location(world, seatX, tableSurfaceCenter.getY() + 3.15, seatZ);

            seats.add(new SeatPosition(
                    i, seatMountLoc, headLoc, tallyLoc, glassLoc,
                    revolverRestLoc, privateCardLoc, miniHoloLoc, spotlightLoc, yawToCenter
            ));
        }
        return seats;
    }

    private static double[] computeRimPoint(double theta, double baseRadius, TableShape shape) {
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return switch (shape) {
            case CIRCLE -> new double[]{baseRadius * cos, baseRadius * sin};
            case OVAL -> new double[]{getRadiusX(baseRadius, shape) * cos, getRadiusZ(baseRadius, shape) * sin};
            case OCTAGON -> {
                double ax = Math.abs(cos);
                double az = Math.abs(sin);
                double diagLimit = baseRadius * 1.41421356 * 0.96;
                double scaleAxis = baseRadius / Math.max(1.0E-5, Math.max(ax, az));
                double scaleDiag = diagLimit / Math.max(1.0E-5, ax + az);
                double r = Math.min(scaleAxis, scaleDiag);
                yield new double[]{r * cos, r * sin};
            }
        };
    }
}
