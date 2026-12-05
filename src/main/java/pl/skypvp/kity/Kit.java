package pl.skypvp.kity;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Jeden zestaw (kit). Cooldown w sekundach: 0 = brak, -1 = jednorazowy. */
public final class Kit {

    private final String name;
    private String displayName;
    private Material icon;
    private long cooldown;
    private List<ItemStack> items;

    public Kit(String name, String displayName, Material icon, long cooldown, List<ItemStack> items) {
        this.name = name;
        this.displayName = displayName;
        this.icon = icon;
        this.cooldown = cooldown;
        this.items = items;
    }

    public String name() {
        return name;
    }

    public String displayName() {
        return displayName;
    }

    public Material icon() {
        return icon;
    }

    public long cooldown() {
        return cooldown;
    }

    public List<ItemStack> items() {
        return items;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public void setIcon(Material icon) {
        this.icon = icon;
    }

    public void setCooldown(long cooldown) {
        this.cooldown = cooldown;
    }

    public void setItems(List<ItemStack> items) {
        this.items = items;
    }
}
