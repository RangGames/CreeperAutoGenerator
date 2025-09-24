package wiki.creeper.plotfarm.storage.dao;

import java.util.UUID;

public interface PayoutDao {

    void insertIgnore(UUID plotId, long periodStart, int itemsGiven);
}
