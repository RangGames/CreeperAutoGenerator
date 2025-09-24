package wiki.creeper.plotfarm.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import wiki.creeper.plotfarm.crop.CropType;

public final class PlotRecord {
    private final UUID plotId;
    private final UUID islandId;
    private final UUID ownerUuid;
    private final CropType cropType;
    private final int tier;
    private final int radius;
    private final double efficiencyMultiplier;
    private final double capacityPerHour;
    private final double tilesWeight;
    private final double alphaUsed;
    private final String world;
    private final int x;
    private final int y;
    private final int z;
    private final String farmWorld;
    private final Integer farmX;
    private final Integer farmY;
    private final Integer farmZ;
    private final String homeServer;
    private final int intervalMinutes;
    private final double remainder;
    private final long nextAt;
    private final boolean active;
    private final Instant createdAt;

    private PlotRecord(Builder builder) {
        this.plotId = builder.plotId;
        this.islandId = builder.islandId;
        this.ownerUuid = builder.ownerUuid;
        this.cropType = builder.cropType;
        this.tier = builder.tier;
        this.radius = builder.radius;
        this.efficiencyMultiplier = builder.efficiencyMultiplier;
        this.capacityPerHour = builder.capacityPerHour;
        this.tilesWeight = builder.tilesWeight;
        this.alphaUsed = builder.alphaUsed;
        this.world = builder.world;
        this.x = builder.x;
        this.y = builder.y;
        this.z = builder.z;
        this.farmWorld = builder.farmWorld;
        this.farmX = builder.farmX;
        this.farmY = builder.farmY;
        this.farmZ = builder.farmZ;
        this.homeServer = builder.homeServer;
        this.intervalMinutes = builder.intervalMinutes;
        this.remainder = builder.remainder;
        this.nextAt = builder.nextAt;
        this.active = builder.active;
        this.createdAt = builder.createdAt;
    }

    public UUID plotId() {
        return plotId;
    }

    public UUID islandId() {
        return islandId;
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public CropType cropType() {
        return cropType;
    }

    public int tier() {
        return tier;
    }

    public int radius() {
        return radius;
    }

    public double efficiencyMultiplier() {
        return efficiencyMultiplier;
    }

    public double capacityPerHour() {
        return capacityPerHour;
    }

    public double tilesWeight() {
        return tilesWeight;
    }

    public double alphaUsed() {
        return alphaUsed;
    }

    public String world() {
        return world;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public String farmWorld() {
        return farmWorld;
    }

    public Integer farmX() {
        return farmX;
    }

    public Integer farmY() {
        return farmY;
    }

    public Integer farmZ() {
        return farmZ;
    }

    public String homeServer() {
        return homeServer;
    }

    public int intervalMinutes() {
        return intervalMinutes;
    }

    public double remainder() {
        return remainder;
    }

    public long nextAt() {
        return nextAt;
    }

    public boolean active() {
        return active;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public PlotRecord withCapacity(double capacityPerHour, double tilesWeight, double alphaUsed) {
        return builder()
                .plotId(plotId)
                .islandId(islandId)
                .ownerUuid(ownerUuid)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiencyMultiplier)
                .capacityPerHour(capacityPerHour)
                .tilesWeight(tilesWeight)
                .alphaUsed(alphaUsed)
                .world(world)
                .coordinates(x, y, z)
                .farmLocation(farmWorld, farmX, farmY, farmZ)
                .homeServer(homeServer)
                .intervalMinutes(intervalMinutes)
                .remainder(remainder)
                .nextAt(nextAt)
                .active(active)
                .createdAt(createdAt)
                .build();
    }

    public PlotRecord withScheduling(double remainder, long nextAt) {
        return builder()
                .plotId(plotId)
                .islandId(islandId)
                .ownerUuid(ownerUuid)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiencyMultiplier)
                .capacityPerHour(capacityPerHour)
                .tilesWeight(tilesWeight)
                .alphaUsed(alphaUsed)
                .world(world)
                .coordinates(x, y, z)
                .farmLocation(farmWorld, farmX, farmY, farmZ)
                .homeServer(homeServer)
                .intervalMinutes(intervalMinutes)
                .remainder(remainder)
                .nextAt(nextAt)
                .active(active)
                .createdAt(createdAt)
                .build();
    }

    public PlotRecord withFarmLocation(String farmWorld, Integer farmX, Integer farmY, Integer farmZ) {
        return builder()
                .plotId(plotId)
                .islandId(islandId)
                .ownerUuid(ownerUuid)
                .cropType(cropType)
                .tier(tier)
                .radius(radius)
                .efficiencyMultiplier(efficiencyMultiplier)
                .capacityPerHour(capacityPerHour)
                .tilesWeight(tilesWeight)
                .alphaUsed(alphaUsed)
                .world(world)
                .coordinates(x, y, z)
                .farmLocation(farmWorld, farmX, farmY, farmZ)
                .homeServer(homeServer)
                .intervalMinutes(intervalMinutes)
                .remainder(remainder)
                .nextAt(nextAt)
                .active(active)
                .createdAt(createdAt)
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private UUID plotId;
        private UUID islandId;
        private UUID ownerUuid;
        private CropType cropType;
        private int tier = 1;
        private int radius = 6;
        private double efficiencyMultiplier = 1.0D;
        private double capacityPerHour;
        private double tilesWeight;
        private double alphaUsed = 0.92D;
        private String world;
        private int x;
        private int y;
        private int z;
        private String farmWorld;
        private Integer farmX;
        private Integer farmY;
        private Integer farmZ;
        private String homeServer;
        private int intervalMinutes = 5;
        private double remainder;
        private long nextAt;
        private boolean active = true;
        private Instant createdAt = Instant.now();

        public Builder plotId(UUID plotId) {
            this.plotId = Objects.requireNonNull(plotId, "plotId");
            return this;
        }

        public Builder islandId(UUID islandId) {
            this.islandId = Objects.requireNonNull(islandId, "islandId");
            return this;
        }

        public Builder ownerUuid(UUID ownerUuid) {
            this.ownerUuid = Objects.requireNonNull(ownerUuid, "ownerUuid");
            return this;
        }

        public Builder cropType(CropType cropType) {
            this.cropType = Objects.requireNonNull(cropType, "cropType");
            return this;
        }

        public Builder tier(int tier) {
            this.tier = tier;
            return this;
        }

        public Builder radius(int radius) {
            this.radius = radius;
            return this;
        }

        public Builder efficiencyMultiplier(double efficiencyMultiplier) {
            this.efficiencyMultiplier = efficiencyMultiplier;
            return this;
        }

        public Builder capacityPerHour(double capacityPerHour) {
            this.capacityPerHour = capacityPerHour;
            return this;
        }

        public Builder tilesWeight(double tilesWeight) {
            this.tilesWeight = tilesWeight;
            return this;
        }

        public Builder alphaUsed(double alphaUsed) {
            this.alphaUsed = alphaUsed;
            return this;
        }

        public Builder world(String world) {
            this.world = Objects.requireNonNull(world, "world");
            return this;
        }

        public Builder coordinates(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        public Builder farmLocation(String farmWorld, Integer farmX, Integer farmY, Integer farmZ) {
            this.farmWorld = farmWorld;
            this.farmX = farmX;
            this.farmY = farmY;
            this.farmZ = farmZ;
            return this;
        }

        public Builder homeServer(String homeServer) {
            this.homeServer = Objects.requireNonNull(homeServer, "homeServer");
            return this;
        }

        public Builder intervalMinutes(int intervalMinutes) {
            this.intervalMinutes = intervalMinutes;
            return this;
        }

        public Builder remainder(double remainder) {
            this.remainder = remainder;
            return this;
        }

        public Builder nextAt(long nextAt) {
            this.nextAt = nextAt;
            return this;
        }

        public Builder active(boolean active) {
            this.active = active;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
            return this;
        }

        public PlotRecord build() {
            Objects.requireNonNull(plotId, "plotId");
            Objects.requireNonNull(islandId, "islandId");
            Objects.requireNonNull(ownerUuid, "ownerUuid");
            Objects.requireNonNull(cropType, "cropType");
            Objects.requireNonNull(world, "world");
            Objects.requireNonNull(homeServer, "homeServer");
            Objects.requireNonNull(createdAt, "createdAt");
            return new PlotRecord(this);
        }
    }
}
