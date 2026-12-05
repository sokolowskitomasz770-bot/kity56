package pl.skypvp.kity;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class KityPlugin extends JavaPlugin {

    private KitManager manager;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();

        manager = new KitManager(this);
        manager.load();

        KitMenu menu = new KitMenu(manager);
        getServer().getPluginManager().registerEvents(menu, this);

        AdminKitMenu adminMenu = new AdminKitMenu(this, manager);
        getServer().getPluginManager().registerEvents(adminMenu, this);

        KitCommand commands = new KitCommand(manager, menu, adminMenu);
        for (String name : List.of("kit", "akit")) {
            PluginCommand command = getCommand(name);
            if (command != null) {
                command.setExecutor(commands);
                command.setTabCompleter(commands);
            }
        }
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.saveData();
        }
    }
}
