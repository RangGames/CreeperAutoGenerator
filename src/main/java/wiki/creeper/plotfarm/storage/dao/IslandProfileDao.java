package wiki.creeper.plotfarm.storage.dao;

import java.util.Optional;
import java.util.UUID;

import wiki.creeper.plotfarm.model.IslandProfileRecord;

public interface IslandProfileDao {

    Optional<IslandProfileRecord> findById(UUID islandId);

    void save(IslandProfileRecord record);

    void updateSlots(UUID islandId, int plotSlots);
}
