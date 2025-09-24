package wiki.creeper.plotfarm.api;

import java.time.Instant;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import wiki.creeper.plotfarm.crop.CropType;

public record PlotSnapshot(
        UUID plotId,
        UUID islandId,
        UUID ownerUuid,
        CropType cropType,
        int tier,
        int radius,
        double efficiencyMultiplier,
        double capacityPerHour,
        double tilesWeight,
        double alphaUsed,
        String world,
        int x,
        int y,
        int z,
        String farmWorld,
        Integer farmX,
        Integer farmY,
        Integer farmZ,
        String homeServer,
        int intervalMinutes,
        double remainder,
        long nextAt,
        boolean active,
        Instant createdAt
) {

    public Location toLocation() {
        World w = Bukkit.getWorld(world);
        if (w == null) {
            return null;
        }
        return new Location(w, x, y, z);
    }

    public Location farmLocation() {
        if (farmWorld == null || farmX == null || farmY == null || farmZ == null) {
            return null;
        }
        World w = Bukkit.getWorld(farmWorld);
        if (w == null) {
            return null;
        }
        return new Location(w, farmX, farmY, farmZ);
    }
}
