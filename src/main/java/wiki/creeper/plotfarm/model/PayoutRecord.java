package wiki.creeper.plotfarm.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class PayoutRecord {
    private final long id;
    private final UUID plotId;
    private final long periodStart;
    private final int itemsGiven;
    private final Instant createdAt;

    public PayoutRecord(long id, UUID plotId, long periodStart, int itemsGiven, Instant createdAt) {
        this.id = id;
        this.plotId = Objects.requireNonNull(plotId, "plotId");
        this.periodStart = periodStart;
        this.itemsGiven = itemsGiven;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public long id() {
        return id;
    }

    public UUID plotId() {
        return plotId;
    }

    public long periodStart() {
        return periodStart;
    }

    public int itemsGiven() {
        return itemsGiven;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
