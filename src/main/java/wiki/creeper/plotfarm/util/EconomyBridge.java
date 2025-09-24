package wiki.creeper.plotfarm.util;

import java.util.logging.Logger;

import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;

public final class EconomyBridge {

    private Economy economy;
    private final Logger logger;

    public EconomyBridge(Logger logger) {
        this.logger = logger;
    }

    public void hook(JavaPlugin plugin) {
        if (economy != null) {
            return;
        }
        RegisteredServiceProvider<Economy> provider = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (provider != null) {
            economy = provider.getProvider();
            logger.info("Hooked into Vault economy: " + economy.getName());
        } else {
            logger.warning("No Vault economy provider found; plot upgrades will be free.");
        }
    }

    public boolean withdraw(Player player, double amount) {
        if (economy == null || amount <= 0) {
            return true;
        }
        EconomyResponse response = economy.withdrawPlayer(player, amount);
        if (!response.transactionSuccess()) {
            player.sendMessage(response.errorMessage);
        }
        return response.transactionSuccess();
    }

    public boolean hasBalance(Player player, double amount) {
        if (economy == null || amount <= 0) {
            return true;
        }
        return economy.getBalance(player) >= amount;
    }
}
