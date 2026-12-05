package pl.skypvp.kity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class KitMenu implements Listener {

    private static final int MAX_LORE_ITEMS = 10;

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;
        private List<Kit> kits;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final KitManager manager;

    public KitMenu(KitManager manager) {
        this.manager = manager;
    }

    public void open(Player player) {
        List<Kit> kits = new ArrayList<>(manager.kits());
        if (kits.isEmpty()) {
            player.sendMessage(Component.text("Nie ma jeszcze żadnych zestawów.", NamedTextColor.RED));
            return;
        }

        int rows = Math.min(6, Math.max(1, (kits.size() + 8) / 9));
        Holder holder = new Holder();
        holder.kits = kits;
        Inventory inventory = Bukkit.createInventory(holder, rows * 9, Text.legacy("&8Zestawy (kity)"));
        holder.inventory = inventory;

        for (int i = 0; i < kits.size() && i < rows * 9; i++) {
            inventory.setItem(i, display(player, kits.get(i)));
        }
        player.openInventory(inventory);
    }

    private ItemStack display(Player player, Kit kit) {
        ItemStack stack = new ItemStack(kit.icon());
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.legacy(kit.displayName()));

        List<Component> lore = new ArrayList<>();
        long left = manager.cooldownLeftMillis(player, kit);
        if (!manager.canUse(player, kit)) {
            lore.add(Text.legacy("&cBrak dostępu do tego zestawu"));
        } else if (left < 0) {
            lore.add(Text.legacy("&cJednorazowy - już odebrany"));
        } else if (left > 0) {
            lore.add(Text.legacy("&eDostępny za: &f" + Text.formatTime((left + 999) / 1000)));
        } else {
            lore.add(Text.legacy("&aKliknij, aby odebrać"));
        }

        lore.add(Component.empty());
        lore.add(Text.legacy("&7Zawartość:"));
        List<ItemStack> items = kit.items();
        for (int i = 0; i < items.size(); i++) {
            if (i >= MAX_LORE_ITEMS) {
                lore.add(Text.legacy("&8... i " + (items.size() - MAX_LORE_ITEMS) + " więcej"));
                break;
            }
            ItemStack item = items.get(i);
            lore.add(Component.text("- ", NamedTextColor.GRAY)
                    .append(Component.translatable(item.translationKey()).color(NamedTextColor.WHITE))
                    .append(Component.text(" x" + item.getAmount(), NamedTextColor.GRAY))
                    .decoration(TextDecoration.ITALIC, false));
        }

        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }
        int slot = event.getSlot();
        if (slot < 0 || slot >= holder.kits.size()) {
            return;
        }

        Kit kit = holder.kits.get(slot);
        manager.claim(player, kit);
        event.getInventory().setItem(slot, display(player, kit));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }
}
