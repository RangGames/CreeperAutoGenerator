package wiki.creeper.plotfarm.storage.dao;

import java.util.UUID;

import wiki.creeper.plotfarm.model.ScanSnapshotRecord;

public interface ScanSnapshotDao {

    void save(ScanSnapshotRecord snapshot);

    int countRecent(UUID plotId, int limit);
}
