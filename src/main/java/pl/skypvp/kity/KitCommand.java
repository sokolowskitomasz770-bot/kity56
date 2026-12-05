package pl.skypvp.kity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Obsługuje /kit (gracze) oraz /akit (administracja). */
public final class KitCommand implements TabExecutor {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private final KitManager manager;
    private final KitMenu menu;
    private final AdminKitMenu adminMenu;

    public KitCommand(KitManager manager, KitMenu menu, AdminKitMenu adminMenu) {
        this.manager = manager;
        this.menu = menu;
        this.adminMenu = adminMenu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("akit")) {
            return admin(sender, args);
        }
        return player(sender, args);
    }

    // ---------- /kit ----------

    private boolean player(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Tę komendę może użyć tylko gracz.");
            return true;
        }
        if (args.length == 0) {
            menu.open(player);
            return true;
        }
        Kit kit = manager.get(args[0]);
        if (kit == null) {
            error(player, "Nie ma takiego zestawu.");
            return true;
        }
        manager.claim(player, kit);
        return true;
    }

    // ---------- /akit ----------

    private boolean admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("kity.admin")) {
            error(sender, "Brak uprawnień.");
            return true;
        }
        if (args.length == 0) {
            if (sender instanceof Player player) {
                adminMenu.open(player);
            } else {
                help(sender);
            }
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(sender, args);
            case "delete" -> delete(sender, args);
            case "cooldown" -> cooldown(sender, args);
            case "icon" -> icon(sender, args);
            case "nazwa" -> rename(sender, args);
            case "give" -> give(sender, args);
            case "list" -> list(sender);
            case "reload" -> {
                manager.load();
                ok(sender, "Przeładowano kity.");
            }
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender sender) {
        sender.sendMessage(Component.text("--- Kity: komendy administratora ---", NamedTextColor.GOLD));
        String[] lines = {
                "/akit - otwiera menu administratora (GUI do edycji kitów)",
                "/akit create <nazwa> [cooldown_sek] - zapisz swój ekwipunek jako kit",
                "/akit delete <nazwa> - usuń kit",
                "/akit cooldown <nazwa> <sek> - cooldown (0 = brak, -1 = jednorazowy)",
                "/akit icon <nazwa> - ikona kitu = przedmiot w ręce",
                "/akit nazwa <nazwa> <tekst> - wyświetlana nazwa (kolory: &a, &6...)",
                "/akit give <gracz> <nazwa> - daj kit graczowi (bez limitów)",
                "/akit list - lista kitów",
                "/akit reload - przeładuj pliki"
        };
        for (String line : lines) {
            sender.sendMessage(Component.text(line, NamedTextColor.GRAY));
        }
        sender.sendMessage(Component.text(
                "Uprawnienie do kitu: kity.kit.<nazwa> (nadajesz je w LuckPerms)", NamedTextColor.YELLOW));
    }

    private void create(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            error(sender, "Tę komendę może użyć tylko gracz.");
            return;
        }
        if (args.length < 2) {
            error(sender, "Użycie: /akit create <nazwa> [cooldown_sek]");
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        if (!NAME.matcher(name).matches()) {
            error(sender, "Nazwa może zawierać tylko a-z, 0-9, _ i - (do 32 znaków).");
            return;
        }

        Long cooldown = null;
        if (args.length >= 3) {
            try {
                cooldown = Long.parseLong(args[2]);
            } catch (NumberFormatException e) {
                error(sender, "Cooldown musi być liczbą sekund.");
                return;
            }
        }

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
            }
        }
        if (items.isEmpty()) {
            error(sender, "Twój ekwipunek jest pusty - nie ma czego zapisać.");
            return;
        }

        Kit kit = manager.get(name);
        boolean existed = kit != null;
        if (kit == null) {
            kit = new Kit(name, "&f" + name, items.get(0).getType(),
                    cooldown == null ? 0 : cooldown, items);
        } else {
            kit.setItems(items);
            if (cooldown != null) {
                kit.setCooldown(cooldown);
            }
        }
        manager.put(kit);
        ok(sender, (existed ? "Zaktualizowano" : "Utworzono") + " kit '" + name + "' (" + items.size()
                + " przedmiotów). Uprawnienie: kity.kit." + name);
    }

    private void delete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            error(sender, "Użycie: /akit delete <nazwa>");
            return;
        }
        if (manager.remove(args[1])) {
            ok(sender, "Usunięto kit '" + args[1].toLowerCase(Locale.ROOT) + "'.");
        } else {
            error(sender, "Nie ma takiego kitu.");
        }
    }

    private void cooldown(CommandSender sender, String[] args) {
        if (args.length < 3) {
            error(sender, "Użycie: /akit cooldown <nazwa> <sekundy> (0 = brak, -1 = jednorazowy)");
            return;
        }
        Kit kit = manager.get(args[1]);
        if (kit == null) {
            error(sender, "Nie ma takiego kitu.");
            return;
        }
        long seconds;
        try {
            seconds = Long.parseLong(args[2]);
        } catch (NumberFormatException e) {
            error(sender, "Podaj liczbę sekund.");
            return;
        }
        kit.setCooldown(seconds);
        manager.saveKits();
        ok(sender, "Ustawiono cooldown kitu '" + kit.name() + "': " + describeCooldown(seconds) + ".");
    }

    private void icon(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            error(sender, "Tę komendę może użyć tylko gracz.");
            return;
        }
        if (args.length < 2) {
            error(sender, "Użycie: /akit icon <nazwa> (trzymaj przedmiot w ręce)");
            return;
        }
        Kit kit = manager.get(args[1]);
        if (kit == null) {
            error(sender, "Nie ma takiego kitu.");
            return;
        }
        Material material = player.getInventory().getItemInMainHand().getType();
        if (material.isAir()) {
            error(sender, "Weź do ręki przedmiot, który ma być ikoną.");
            return;
        }
        kit.setIcon(material);
        manager.saveKits();
        ok(sender, "Zmieniono ikonę kitu '" + kit.name() + "'.");
    }

    private void rename(CommandSender sender, String[] args) {
        if (args.length < 3) {
            error(sender, "Użycie: /akit nazwa <nazwa> <tekst z kolorami, np. &6Złoty kit>");
            return;
        }
        Kit kit = manager.get(args[1]);
        if (kit == null) {
            error(sender, "Nie ma takiego kitu.");
            return;
        }
        kit.setDisplayName(String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
        manager.saveKits();
        ok(sender, "Zmieniono wyświetlaną nazwę kitu '" + kit.name() + "'.");
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            error(sender, "Użycie: /akit give <gracz> <nazwa>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            error(sender, "Tego gracza nie ma online.");
            return;
        }
        Kit kit = manager.get(args[2]);
        if (kit == null) {
            error(sender, "Nie ma takiego kitu.");
            return;
        }
        manager.giveItems(target, kit);
        ok(sender, "Dano kit '" + kit.name() + "' graczowi " + target.getName() + ".");
    }

    private void list(CommandSender sender) {
        if (manager.kits().isEmpty()) {
            sender.sendMessage(Component.text("Nie ma jeszcze żadnych kitów.", NamedTextColor.GRAY));
            return;
        }
        sender.sendMessage(Component.text("Kity:", NamedTextColor.GOLD));
        for (Kit kit : manager.kits()) {
            sender.sendMessage(Component.text(
                    "- " + kit.name() + " | cooldown: " + describeCooldown(kit.cooldown())
                            + " | uprawnienie: kity.kit." + kit.name(), NamedTextColor.GRAY));
        }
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

    private void ok(CommandSender sender, String message) {
        sender.sendMessage(Component.text(message, NamedTextColor.GREEN));
    }

    private void error(CommandSender sender, String message) {
        sender.sendMessage(Component.text(message, NamedTextColor.RED));
    }

    // ---------- podpowiedzi (Tab) ----------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = new ArrayList<>();

        if (command.getName().equalsIgnoreCase("akit")) {
            if (!sender.hasPermission("kity.admin")) {
                return options;
            }
            if (args.length == 1) {
                options.addAll(List.of("create", "delete", "cooldown", "icon", "nazwa", "give", "list", "reload", "help"));
            } else if (args.length == 2) {
                String sub = args[0].toLowerCase(Locale.ROOT);
                if (sub.equals("give")) {
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        options.add(online.getName());
                    }
                } else if (List.of("create", "delete", "cooldown", "icon", "nazwa").contains(sub)) {
                    for (Kit kit : manager.kits()) {
                        options.add(kit.name());
                    }
                }
            } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
                for (Kit kit : manager.kits()) {
                    options.add(kit.name());
                }
            }
        } else if (args.length == 1 && sender instanceof Player player) {
            for (Kit kit : manager.kits()) {
                if (manager.canUse(player, kit)) {
                    options.add(kit.name());
                }
            }
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }
}
