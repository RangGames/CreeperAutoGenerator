package wiki.creeper.plotfarm.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlotManager {
    Optional<PlotSnapshot> find(UUID plotId);

    List<PlotSnapshot> listByIsland(UUID islandId);
}
