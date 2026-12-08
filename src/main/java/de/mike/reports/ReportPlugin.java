package de.mike.reports;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public class ReportPlugin extends JavaPlugin implements CommandExecutor, Listener {

    private final String P = "§cOpsucht>> §7";
    private final Map<UUID, String> targetMap = new HashMap<>();

    @Override
    public void onEnable() {
        getCommand("report").setExecutor(this);
        getCommand("reports").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) return true;
        if (c.getName().equalsIgnoreCase("reports")) {
            if (!p.hasPermission("report.admin")) { p.sendMessage(P + "§cKeine Rechte!"); return true; }
            Inventory inv = Bukkit.createInventory(null, 54, "§cOffene Reports");
            if (getConfig().getConfigurationSection("r") != null) {
                for (String id : getConfig().getConfigurationSection("r").getKeys(false)) {
                    inv.addItem(item(Material.PAPER, "§c#" + id + " §e" + getConfig().getString("r." + id + ".target"),
                        "§7Von: §f" + getConfig().getString("r." + id + ".by"),
                        "§7Grund: §c" + getConfig().getString("r." + id + ".reason"),
                        "§aLinks: Annehmen §8| §cRechts: Ablehnen"));
                }
            }
            p.openInventory(inv);
            return true;
        }
        if (a.length == 0) {
            Inventory inv = Bukkit.createInventory(null, 54, "§cSpieler melden");
            for (Player o : Bukkit.getOnlinePlayers()) {
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta m = (SkullMeta) head.getItemMeta();
                m.setOwningPlayer(o);
                m.setDisplayName("§e" + o.getName());
                head.setItemMeta(m);
                inv.addItem(head);
            }
            p.openInventory(inv);
        } else {
            openReasons(p, a[0]);
        }
        return true;
    }

    private void openReasons(Player p, String target) {
        targetMap.put(p.getUniqueId(), target);
        Inventory inv = Bukkit.createInventory(null, 27, "§cGrund: §e" + target);
        inv.setItem(11, item(Material.IRON_SWORD, "§cCHEATING"));
        inv.setItem(12, item(Material.PAPER, "§cBELEIDIGUNG"));
        inv.setItem(13, item(Material.TNT, "§cGRIEFING"));
        inv.setItem(14, item(Material.COMMAND_BLOCK, "§cBUGUSING"));
        inv.setItem(15, item(Material.BOOK, "§cSPAM"));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getCurrentItem() == null) return;
        String t = e.getView().getTitle();
        if (t.equals("§cSpieler melden")) {
            e.setCancelled(true);
            openReasons(p, e.getCurrentItem().getItemMeta().getDisplayName().replace("§e", ""));
        } else if (t.startsWith("§cGrund: §e")) {
            e.setCancelled(true);
            String target = targetMap.remove(p.getUniqueId());
            String reason = e.getCurrentItem().getItemMeta().getDisplayName().replace("§c", "");
            String id = String.valueOf(System.currentTimeMillis()).substring(8);
            getConfig().set("r." + id + ".target", target);
            getConfig().set("r." + id + ".by", p.getName());
            getConfig().set("r." + id + ".reason", reason);
            saveConfig();
            p.closeInventory();
            p.sendMessage(P + "§aDein Report gegen §e" + target + " §awurde aufgenommen.");
            Bukkit.getOnlinePlayers().stream().filter(st -> st.hasPermission("report.admin"))
                .forEach(st -> st.sendMessage(P + "§e" + target + " §7gemeldet von §e" + p.getName() + " §7(§c" + reason + "§7) -> §e/reports"));
        } else if (t.equals("§cOffene Reports")) {
            e.setCancelled(true);
            String id = e.getCurrentItem().getItemMeta().getDisplayName().split(" ")[0].replace("§c#", "");
            String by = getConfig().getString("r." + id + ".by");
            String target = getConfig().getString("r." + id + ".target");
            getConfig().set("r." + id, null);
            saveConfig();
            p.closeInventory();
            boolean ok = e.getClick() == ClickType.LEFT;
            p.sendMessage(P + (ok ? "§aReport #" + id + " angenommen." : "§cReport #" + id + " abgelehnt."));
            Player rep = by != null ? Bukkit.getPlayerExact(by) : null;
            if (rep != null) rep.sendMessage(P + "Dein Report gegen §e" + target + " §7wurde " + (ok ? "§aangenommen." : "§cabgelehnt."));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (e.getPlayer().hasPermission("report.admin") && getConfig().getConfigurationSection("r") != null) {
            int n = getConfig().getConfigurationSection("r").getKeys(false).size();
            if (n > 0) e.getPlayer().sendMessage(P + "Du hast §e" + n + " §7offene Reports (§e/reports§7).");
        }
    }

    private ItemStack item(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        i.setItemMeta(meta);
        return i;
    }
}
