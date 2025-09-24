package wiki.creeper.plotfarm.crop;

import java.util.Locale;
import java.util.Optional;

import org.bukkit.Material;

public enum CropType {
    WHEAT(Material.WHEAT, true),
    CARROT(Material.CARROT, true),
    POTATO(Material.POTATO, true),
    BEETROOT(Material.BEETROOT, true),
    NETHER_WART(Material.NETHER_WART, false),
    SUGAR_CANE(Material.SUGAR_CANE, false),
    CACTUS(Material.CACTUS, false),
    MELON(Material.MELON_SLICE, true),
    PUMPKIN(Material.PUMPKIN, true),
    COCOA(Material.COCOA_BEANS, false),
    BAMBOO(Material.BAMBOO, false);

    private final Material payoutMaterial;
    private final boolean farmlandBased;

    CropType(Material payoutMaterial, boolean farmlandBased) {
        this.payoutMaterial = payoutMaterial;
        this.farmlandBased = farmlandBased;
    }

    public Material payoutMaterial() {
        return payoutMaterial;
    }

    public boolean isFarmlandBased() {
        return farmlandBased;
    }

    public static Optional<CropType> fromString(String input) {
        if (input == null || input.isEmpty()) {
            return Optional.empty();
        }
        final String normalized = input.toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (CropType value : values()) {
            if (value.name().equals(normalized)) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
