package wiki.creeper.plotfarm.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class ScanSnapshotRecord {
    private final long id;
    private final UUID plotId;
    private final int tiles;
    private final double tilesWeight;
    private final double effectiveTiles;
    private final double capacityPerHour;
    private final String scanner;
    private final Instant createdAt;

    public ScanSnapshotRecord(
            long id,
            UUID plotId,
            int tiles,
            double tilesWeight,
            double effectiveTiles,
            double capacityPerHour,
            String scanner,
            Instant createdAt
    ) {
        this.id = id;
        this.plotId = Objects.requireNonNull(plotId, "plotId");
        this.tiles = tiles;
        this.tilesWeight = tilesWeight;
        this.effectiveTiles = effectiveTiles;
        this.capacityPerHour = capacityPerHour;
        this.scanner = Objects.requireNonNull(scanner, "scanner");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public long id() {
        return id;
    }

    public UUID plotId() {
        return plotId;
    }

    public int tiles() {
        return tiles;
    }

    public double tilesWeight() {
        return tilesWeight;
    }

    public double effectiveTiles() {
        return effectiveTiles;
    }

    public double capacityPerHour() {
        return capacityPerHour;
    }

    public String scanner() {
        return scanner;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
