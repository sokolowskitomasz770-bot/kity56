package pl.skypvp.kity;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Menu administratora (/akit): tworzenie i edycja kitów w grze. */
public final class AdminKitMenu implements Listener {

    private static final String PERMISSION = "kity.admin";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private static final int SLOT_CONTENTS = 10;
    private static final int SLOT_COOLDOWN = 11;
    private static final int SLOT_ONCE = 12;
    private static final int SLOT_ICON = 13;
    private static final int SLOT_NAME = 14;
    private static final int SLOT_PERMISSION = 15;
    private static final int SLOT_DELETE = 16;
    private static final int SLOT_BACK = 22;
    private static final int SLOT_NEW_KIT = 49;

    private static final class MainHolder implements InventoryHolder {
        private Inventory inventory;
        private List<Kit> kits;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class EditHolder implements InventoryHolder {
        private Inventory inventory;
        private String kit;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class ContentsHolder implements InventoryHolder {
        private Inventory inventory;
        private String kit;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private enum Action { NEW_KIT, RENAME, COOLDOWN }

    private record Pending(Action action, String kit) {
    }

    private final KityPlugin plugin;
    private final KitManager manager;
    /** Gracze, którzy wpisują coś na czacie. */
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public AdminKitMenu(KityPlugin plugin, KitManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    // ---------- otwieranie menu ----------

    /** Lista wszystkich kitów + przycisk "Nowy kit". */
    public void open(Player player) {
        List<Kit> kits = new ArrayList<>(manager.kits());
        MainHolder holder = new MainHolder();
        holder.kits = kits;
        Inventory inventory = Bukkit.createInventory(holder, 54, Text.legacy("&cAdmin: kity"));
        holder.inventory = inventory;

        for (int i = 0; i < kits.size() && i < 45; i++) {
            inventory.setItem(i, mainDisplay(kits.get(i)));
        }
        inventory.setItem(SLOT_NEW_KIT, item(Material.EMERALD, "&aNowy kit",
                "&7Kliknij, aby stworzyć nowy kit", "&7(nazwę wpiszesz na czacie)"));
        player.openInventory(inventory);
    }

    private void openEdit(Player player, Kit kit) {
        EditHolder holder = new EditHolder();
        holder.kit = kit.name();
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.legacy("&cEdycja: " + kit.name()));
        holder.inventory = inventory;
        fillEdit(inventory, kit);
        player.openInventory(inventory);
    }

    private void openContents(Player player, Kit kit) {
        ContentsHolder holder = new ContentsHolder();
        holder.kit = kit.name();
        Inventory inventory = Bukkit.createInventory(holder, 54, Text.legacy("&cZawartość: " + kit.name()));
        holder.inventory = inventory;

        List<ItemStack> items = kit.items();
        for (int i = 0; i < items.size() && i < 54; i++) {
            inventory.setItem(i, items.get(i).clone());
        }
        player.openInventory(inventory);
        player.sendMessage(Component.text(
                "Wkładaj i wyjmuj przedmioty. Zamknij okno (Esc), aby zapisać zawartość.", NamedTextColor.YELLOW));
    }

    // ---------- wygląd przedmiotów w menu ----------

    private ItemStack mainDisplay(Kit kit) {
        return item(kit.icon(), kit.displayName(),
                "&7Nazwa: &f" + kit.name(),
                "&7Cooldown: &f" + describeCooldown(kit.cooldown()),
                "&7Przedmiotów: &f" + kit.items().size(),
                "&7Uprawnienie: &fkity.kit." + kit.name(),
                "",
                "&aKliknij, aby edytować");
    }

    private void fillEdit(Inventory inventory, Kit kit) {
        boolean once = kit.cooldown() < 0;

        inventory.setItem(SLOT_CONTENTS, item(Material.CHEST, "&eZawartość",
                "&7Przedmiotów: &f" + kit.items().size(),
                "",
                "&aKliknij, aby edytować",
                "&7(zamknij okno, aby zapisać)"));

        inventory.setItem(SLOT_COOLDOWN, item(Material.CLOCK, "&eCooldown",
                "&7Obecnie: &f" + describeCooldown(kit.cooldown()),
                "",
                "&aLPM &7- +1 godzina",
                "&cPPM &7- -1 godzina",
                "&aShift + LPM &7- +1 dzień",
                "&cShift + PPM &7- -1 dzień",
                "&eQ &7- wpisz sekundy na czacie"));

        inventory.setItem(SLOT_ONCE, item(once ? Material.LIME_DYE : Material.GRAY_DYE,
                "&eJednorazowy: " + (once ? "&aTAK" : "&cNIE"),
                "&7Kit można odebrać tylko raz",
                "",
                "&aKliknij, aby przełączyć"));

        inventory.setItem(SLOT_ICON, item(kit.icon(), "&eIkona",
                "&7Weź przedmiot na kursor",
                "&7i kliknij tutaj, aby ustawić ikonę"));

        inventory.setItem(SLOT_NAME, item(Material.NAME_TAG, "&eNazwa",
                "&7Obecnie: &r" + kit.displayName(),
                "",
                "&aKliknij, aby zmienić (czat, kolory przez &)"));

        inventory.setItem(SLOT_PERMISSION, item(Material.PAPER, "&eUprawnienie",
                "&fkity.kit." + kit.name(),
                "&7Nadaj je grupie w LuckPerms"));

        inventory.setItem(SLOT_DELETE, item(Material.TNT, "&cUsuń kit",
                "&7Shift + LPM, aby usunąć"));

        inventory.setItem(SLOT_BACK, item(Material.ARROW, "&7Powrót",
                "&7Wróć do listy kitów"));
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.legacy(name));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            lines.add(Text.legacy(line));
        }
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    private String describeCooldown(long seconds) {
        if (seconds < 0) {
            return "jednorazowy";
        }
        if (seconds == 0) {
            return "brak";
        }
        return Text.formatTime(seconds);
    }

    // ---------- kliknięcia ----------

    /** Wspólne sprawdzenia dla menu administratora. Zwraca gracza albo null. */
    private Player guard(InventoryClickEvent event) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return null;
        }
        if (!player.hasPermission(PERMISSION)) {
            player.closeInventory();
            return null;
        }
        if (event.getClickedInventory() != event.getInventory()) {
            return null;
        }
        return player;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof MainHolder main) {
            handleMain(event, main);
        } else if (holder instanceof EditHolder edit) {
            handleEdit(event, edit);
        }
        // Menu zawartości (ContentsHolder) nie jest blokowane - tam wkładasz przedmioty.
    }

    private void handleMain(InventoryClickEvent event, MainHolder holder) {
        Player player = guard(event);
        if (player == null) {
            return;
        }
        int slot = event.getSlot();
        if (slot == SLOT_NEW_KIT) {
            startPending(player, Action.NEW_KIT, null);
            return;
        }
        if (slot >= 0 && slot < holder.kits.size() && slot < 45) {
            Kit kit = manager.get(holder.kits.get(slot).name());
            if (kit != null) {
                openEdit(player, kit);
            }
        }
    }

    private void handleEdit(InventoryClickEvent event, EditHolder holder) {
        Player player = guard(event);
        if (player == null) {
            return;
        }
        Kit kit = manager.get(holder.kit);
        if (kit == null) {
            player.closeInventory();
            return;
        }

        ClickType click = event.getClick();
        switch (event.getSlot()) {
            case SLOT_CONTENTS -> openContents(player, kit);
            case SLOT_COOLDOWN -> {
                if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
                    startPending(player, Action.COOLDOWN, kit.name());
                    return;
                }
                long delta = 0;
                if (click == ClickType.LEFT) {
                    delta = 3600;
                } else if (click == ClickType.RIGHT) {
                    delta = -3600;
                } else if (click == ClickType.SHIFT_LEFT) {
                    delta = 86400;
                } else if (click == ClickType.SHIFT_RIGHT) {
                    delta = -86400;
                }
                if (delta != 0) {
                    long base = Math.max(0, kit.cooldown());
                    kit.setCooldown(Math.max(0, base + delta));
                    manager.saveKits();
                    fillEdit(event.getInventory(), kit);
                }
            }
            case SLOT_ONCE -> {
                kit.setCooldown(kit.cooldown() < 0 ? 0 : -1);
                manager.saveKits();
                fillEdit(event.getInventory(), kit);
            }
            case SLOT_ICON -> {
                ItemStack cursor = event.getCursor();
                if (cursor == null || cursor.getType().isAir()) {
                    player.sendMessage(Component.text(
                            "Weź przedmiot na kursor i dopiero kliknij ikonę.", NamedTextColor.RED));
                } else {
                    kit.setIcon(cursor.getType());
                    manager.saveKits();
                    fillEdit(event.getInventory(), kit);
                }
            }
            case SLOT_NAME -> startPending(player, Action.RENAME, kit.name());
            case SLOT_DELETE -> {
                if (click == ClickType.SHIFT_LEFT) {
                    manager.remove(kit.name());
                    player.sendMessage(Component.text("Usunięto kit '" + kit.name() + "'.", NamedTextColor.GREEN));
                    open(player);
                } else {
                    player.sendMessage(Component.text(
                            "Aby usunąć kit, kliknij z wciśniętym Shiftem.", NamedTextColor.RED));
                }
            }
            case SLOT_BACK -> open(player);
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof MainHolder || holder instanceof EditHolder) {
            event.setCancelled(true);
        }
    }

    /** Zamknięcie menu zawartości zapisuje przedmioty do kitu. */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ContentsHolder holder)) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Kit kit = manager.get(holder.kit);
        if (kit == null) {
            return;
        }

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack stack : event.getInventory().getContents()) {
            if (stack != null && !stack.getType().isAir()) {
                items.add(stack.clone());
            }
        }
        kit.setItems(items);
        manager.saveKits();
        player.sendMessage(Component.text(
                "Zapisano zawartość kitu '" + kit.name() + "' (" + items.size() + " przedmiotów).",
                NamedTextColor.GREEN));

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.hasPermission(PERMISSION)) {
                openEdit(player, kit);
            }
        });
    }

    // ---------- wpisywanie na czacie ----------

    private void startPending(Player player, Action action, String kitName) {
        pending.put(player.getUniqueId(), new Pending(action, kitName));
        player.closeInventory();

        String hint = switch (action) {
            case NEW_KIT -> "Wpisz na czacie nazwę nowego kitu (tylko a-z, 0-9, _ i -).";
            case RENAME -> "Wpisz na czacie nową nazwę wyświetlaną (kolory przez &, np. &6Złoty kit).";
            case COOLDOWN -> "Wpisz na czacie cooldown w sekundach (0 = brak, -1 = jednorazowy).";
        };
        player.sendMessage(Component.text(hint + " Wpisz 'anuluj', aby przerwać.", NamedTextColor.YELLOW));
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Pending request = pending.remove(player.getUniqueId());
        if (request == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();

        // Zmiany robimy na głównym wątku serwera
        Bukkit.getScheduler().runTask(plugin, () -> handleChat(player, request, text));
    }

    private void handleChat(Player player, Pending request, String text) {
        if (!player.isOnline() || !player.hasPermission(PERMISSION)) {
            return;
        }

        Kit existing = request.kit() == null ? null : manager.get(request.kit());
        if (text.equalsIgnoreCase("anuluj")) {
            player.sendMessage(Component.text("Anulowano.", NamedTextColor.GRAY));
            if (existing != null) {
                openEdit(player, existing);
            } else {
                open(player);
            }
            return;
        }

        switch (request.action()) {
            case NEW_KIT -> {
                String name = text.toLowerCase(Locale.ROOT);
                if (!NAME.matcher(name).matches()) {
                    player.sendMessage(Component.text(
                            "Nazwa może zawierać tylko a-z, 0-9, _ i - (do 32 znaków).", NamedTextColor.RED));
                    open(player);
                } else if (manager.get(name) != null) {
                    player.sendMessage(Component.text("Kit o takiej nazwie już istnieje.", NamedTextColor.RED));
                    open(player);
                } else {
                    Kit kit = new Kit(name, "&f" + name, Material.CHEST, 0, new ArrayList<>());
                    manager.put(kit);
                    player.sendMessage(Component.text("Utworzono kit '" + name
                            + "'. Dodaj do niego przedmioty w menu (Zawartość).", NamedTextColor.GREEN));
                    openEdit(player, kit);
                }
            }
            case RENAME -> {
                if (existing == null) {
                    open(player);
                    return;
                }
                existing.setDisplayName(text);
                manager.saveKits();
                player.sendMessage(Component.text("Zmieniono nazwę kitu.", NamedTextColor.GREEN));
                openEdit(player, existing);
            }
            case COOLDOWN -> {
                if (existing == null) {
                    open(player);
                    return;
                }
                long seconds;
                try {
                    seconds = Long.parseLong(text);
                } catch (NumberFormatException e) {
                    player.sendMessage(Component.text("To nie jest poprawna liczba.", NamedTextColor.RED));
                    openEdit(player, existing);
                    return;
                }
                existing.setCooldown(Math.max(-1, seconds));
                manager.saveKits();
                player.sendMessage(Component.text("Zapisano cooldown.", NamedTextColor.GREEN));
                openEdit(player, existing);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
