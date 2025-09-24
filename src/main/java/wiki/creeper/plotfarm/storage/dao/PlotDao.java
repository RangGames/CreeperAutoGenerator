package wiki.creeper.plotfarm.storage.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import wiki.creeper.plotfarm.model.PlotRecord;

public interface PlotDao {

    void save(PlotRecord plot);

    Optional<PlotRecord> findById(UUID plotId);

    List<PlotRecord> findByIsland(UUID islandId);

    List<PlotRecord> findAll();

    int countActiveByIsland(UUID islandId);

    List<PlotRecord> findDue(String homeServer, long nowMillis, int limit);

    void updateAfterPayout(UUID plotId, double remainder, long nextAt);

    void updateCapacity(PlotRecord plot);

    void setActive(UUID plotId, boolean active);

    void delete(UUID plotId);

    void updateRadiusTier(UUID plotId, int tier, int radius);

    void updateEfficiency(UUID plotId, double multiplier);

    void setActiveByIsland(UUID islandId, boolean active);

    void updateFarmLocation(UUID plotId, String farmWorld, Integer farmX, Integer farmY, Integer farmZ);
}
