package wiki.creeper.plotfarm.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class IslandProfileRecord {
    private final UUID islandId;
    private final int plotSlots;
    private final Instant lastUpdated;

    public IslandProfileRecord(UUID islandId, int plotSlots, Instant lastUpdated) {
        this.islandId = Objects.requireNonNull(islandId, "islandId");
        this.plotSlots = plotSlots;
        this.lastUpdated = Objects.requireNonNull(lastUpdated, "lastUpdated");
    }

    public UUID islandId() {
        return islandId;
    }

    public int plotSlots() {
        return plotSlots;
    }

    public Instant lastUpdated() {
        return lastUpdated;
    }
}
