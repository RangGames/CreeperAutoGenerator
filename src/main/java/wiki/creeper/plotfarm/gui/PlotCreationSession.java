package wiki.creeper.plotfarm.gui;

import java.util.UUID;

import com.bgsoftware.superiorskyblock.api.island.Island;

public final class PlotCreationSession {
    private final UUID playerId;
    private final Island island;

    public PlotCreationSession(UUID playerId, Island island) {
        this.playerId = playerId;
        this.island = island;
    }

    public UUID playerId() {
        return playerId;
    }

    public Island island() {
        return island;
    }
}
