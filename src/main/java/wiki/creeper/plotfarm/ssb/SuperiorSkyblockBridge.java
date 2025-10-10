package wiki.creeper.plotfarm.ssb;

import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.PlayerRole;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;

public final class SuperiorSkyblockBridge {

    private SuperiorSkyblockBridge() {
    }

    public static boolean isAvailable() {
        return Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2") != null;
    }

    public static Island getIslandAt(Location location) {
        return SuperiorSkyblockAPI.getIslandAt(location);
    }

    public static Optional<Island> getIsland(UUID islandId) {
        return Optional.ofNullable(SuperiorSkyblockAPI.getIslandByUUID(islandId));
    }

    public static Optional<UUID> getIslandId(Island island) {
        if (island == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(island.getUniqueId());
    }

    public static boolean canManage(UUID uniqueId, Island island) {
        if (island == null) {
            return false;
        }
        SuperiorPlayer player = SuperiorSkyblockAPI.getPlayer(uniqueId);
        if (player == null) {
            return false;
        }
        Island playerIsland = player.getIsland();
        return playerIsland != null && playerIsland.equals(island);
    }

    public static Optional<Island> islandOfPlayer(UUID uuid) {
        SuperiorPlayer player = SuperiorSkyblockAPI.getPlayer(uuid);
        if (player == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(player.getIsland());
    }

    public static Optional<UUID> islandUuidAt(Location location) {
        Island island = getIslandAt(location);
        if (island == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(island.getUniqueId());
    }

    public static Optional<String> getIslandRankKey(Island island) {
        if (island == null) {
            return Optional.empty();
        }
        try {
            SuperiorPlayer owner = island.getOwner();
            if (owner != null) {
                PlayerRole role = owner.getPlayerRole();
                if (role != null) {
                    String name = role.getName();
                    if (name != null && !name.isEmpty()) {
                        return Optional.of(name);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }
}
