package pl.skypvp.kity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class KitManager {

    private final KityPlugin plugin;
    private final File kitsFile;
    private final File dataFile;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    /** UUID gracza -> (nazwa kitu -> czas ostatniego odebrania w ms). */
    private final Map<UUID, Map<String, Long>> lastClaim = new HashMap<>();

    public KitManager(KityPlugin plugin) {
        this.plugin = plugin;
        this.kitsFile = new File(plugin.getDataFolder(), "kits.yml");
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
    }

    // ---------- wczytywanie i zapis ----------

    public void load() {
        kits.clear();
        lastClaim.clear();

        YamlConfiguration kitsYaml = YamlConfiguration.loadConfiguration(kitsFile);
        ConfigurationSection kitsSection = kitsYaml.getConfigurationSection("kits");
        if (kitsSection != null) {
            for (String name : kitsSection.getKeys(false)) {
                ConfigurationSection s = kitsSection.getConfigurationSection(name);
                if (s == null) {
                    continue;
                }
                Material icon = Material.matchMaterial(s.getString("icon", "CHEST"));
                if (icon == null) {
                    icon = Material.CHEST;
                }
                List<ItemStack> items = new ArrayList<>();
                List<?> raw = s.getList("items");
                if (raw != null) {
                    for (Object o : raw) {
                        if (o instanceof ItemStack item) {
                            items.add(item);
                        }
                    }
                }
                String key = name.toLowerCase(Locale.ROOT);
                kits.put(key, new Kit(key, s.getString("display-name", "&f" + name), icon,
                        s.getLong("cooldown", 0), items));
            }
        }

        YamlConfiguration dataYaml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection players = dataYaml.getConfigurationSection("players");
        if (players != null) {
            for (String uuidString : players.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(uuidString);
                } catch (IllegalArgumentException ex) {
                    continue;
                }
                ConfigurationSection ps = players.getConfigurationSection(uuidString);
                if (ps == null) {
                    continue;
                }
                Map<String, Long> map = new HashMap<>();
                for (String kitName : ps.getKeys(false)) {
                    map.put(kitName, ps.getLong(kitName));
                }
                lastClaim.put(uuid, map);
            }
        }
    }

    public void saveKits() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Kit kit : kits.values()) {
            String base = "kits." + kit.name();
            yaml.set(base + ".display-name", kit.displayName());
            yaml.set(base + ".icon", kit.icon().name());
            yaml.set(base + ".cooldown", kit.cooldown());
            yaml.set(base + ".items", kit.items());
        }
        try {
            yaml.save(kitsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie udało się zapisać kits.yml: " + e.getMessage());
        }
    }

    public void saveData() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Long>> player : lastClaim.entrySet()) {
            for (Map.Entry<String, Long> entry : player.getValue().entrySet()) {
                yaml.set("players." + player.getKey() + "." + entry.getKey(), entry.getValue());
            }
        }
        try {
            yaml.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie udało się zapisać data.yml: " + e.getMessage());
        }
    }

    // ---------- dostęp do kitów ----------

    public Collection<Kit> kits() {
        return kits.values();
    }

    public Kit get(String name) {
        return name == null ? null : kits.get(name.toLowerCase(Locale.ROOT));
    }

    public void put(Kit kit) {
        kits.put(kit.name(), kit);
        saveKits();
    }

    public boolean remove(String name) {
        Kit removed = kits.remove(name.toLowerCase(Locale.ROOT));
        if (removed == null) {
            return false;
        }
        saveKits();
        return true;
    }

    // ---------- uprawnienia i cooldown (LuckPerms nadaje te uprawnienia) ----------

    /** Uprawnienie do kitu: kity.kit.<nazwa> (admin ma dostęp do wszystkich). */
    public boolean canUse(Player player, Kit kit) {
        return player.hasPermission("kity.admin") || player.hasPermission("kity.kit." + kit.name());
    }

    /** 0 = gotowy, -1 = jednorazowy już odebrany, >0 = pozostały czas w ms. */
    public long cooldownLeftMillis(Player player, Kit kit) {
        if (player.hasPermission("kity.bypass")) {
            return 0;
        }
        Map<String, Long> map = lastClaim.get(player.getUniqueId());
        Long last = map == null ? null : map.get(kit.name());
        if (last == null) {
            return 0;
        }
        if (kit.cooldown() < 0) {
            return -1;
        }
        if (kit.cooldown() == 0) {
            return 0;
        }
        return Math.max(0, last + kit.cooldown() * 1000L - System.currentTimeMillis());
    }

    // ---------- odbieranie ----------

    public void claim(Player player, Kit kit) {
        if (!canUse(player, kit)) {
            player.sendMessage(Component.text("Nie masz dostępu do tego zestawu.", NamedTextColor.RED));
            return;
        }

        long left = cooldownLeftMillis(player, kit);
        if (left < 0) {
            player.sendMessage(Component.text("Ten zestaw jest jednorazowy i już go odebrałeś.", NamedTextColor.RED));
            return;
        }
        if (left > 0) {
            player.sendMessage(Component.text(
                    "Ten zestaw odbierzesz za " + Text.formatTime((left + 999) / 1000) + ".", NamedTextColor.RED));
            return;
        }

        giveItems(player, kit);
        lastClaim.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
                .put(kit.name(), System.currentTimeMillis());
        saveData();

        player.sendMessage(Component.text("Odebrano zestaw ", NamedTextColor.GREEN)
                .append(Text.legacy(kit.displayName()))
                .append(Component.text(".", NamedTextColor.GREEN)));
    }

    /** Daje przedmioty z kitu (bez sprawdzania uprawnień i cooldownu). Nadmiar wypada pod nogi. */
    public void giveItems(Player player, Kit kit) {
        for (ItemStack item : kit.items()) {
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(item.clone());
            for (ItemStack rest : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
        }
    }
}
