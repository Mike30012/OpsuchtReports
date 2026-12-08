package de.mike.reports;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

public class ReportListener implements Listener {

    private final ReportManager m;

    public ReportListener(ReportManager manager) {
        this.m = manager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        if (title.equals("§cReport §8| §7Spieler wählen")) {
            event.setCancelled(true);
            String targetName = clicked.getItemMeta().getDisplayName().replace("§e", "");
            Player target = Bukkit.getPlayerExact(targetName);
            if (target != null) {
                m.pendingTargetName.put(player.getUniqueId(), target.getName());
                m.pendingTargetUuid.put(player.getUniqueId(), target.getUniqueId());
                m.openReasonGui(player, target.getName());
            }
            return;
        }

        if (title.startsWith("§cGrund für §e")) {
            event.setCancelled(true);
            String reason = clicked.getItemMeta().getDisplayName().replace("§c", "");
            String targetName = m.pendingTargetName.get(player.getUniqueId());
            UUID targetUuid = m.pendingTargetUuid.get(player.getUniqueId());
            if (targetName == null || targetUuid == null) return;

            player.closeInventory();
            if (reason.equals("OTHER")) {
                m.waitingForCustomReason.add(player.getUniqueId());
                player.sendMessage(ReportManager.PREFIX + "Bitte schreibe jetzt den §eReport-Grund §7in den Chat:");
                return;
            }
            m.createReport(player, targetName, targetUuid, reason);
            m.pendingTargetName.remove(player.getUniqueId());
            m.pendingTargetUuid.remove(player.getUniqueId());
            return;
        }

        if (title.equals("§cOffene Reports")) {
            event.setCancelled(true);
            String id = clicked.getItemMeta().getDisplayName().split(" ")[0].replace("§c#", "");
            String path = "reports." + id;
            if (!m.reportConfig.contains(path)) return;

            String reporterUuidStr = m.reportConfig.getString(path + ".reporterUuid");
            String reportedName = m.reportConfig.getString(path + ".reportedName");

            if (event.getClick() == ClickType.LEFT) {
                m.reportConfig.set(path + ".status", "RESOLVED");
                m.saveReports();
                player.sendMessage(ReportManager.PREFIX + "§aReport #" + id + " wurde als berechtigt abgeschlossen.");
                notifyReporter(reporterUuidStr, ReportManager.PREFIX + "Dein Report gegen §e" + reportedName + " §7wurde bearbeitet und als §aberechtigt §7eingestuft.");
            } else if (event.getClick() == ClickType.RIGHT) {
                m.reportConfig.set(path + ".status", "REJECTED");
                m.saveReports();
                player.sendMessage(ReportManager.PREFIX + "§cReport #" + id + " wurde abgelehnt.");
                notifyReporter(reporterUuidStr, ReportManager.PREFIX + "Dein Report gegen §e" + reportedName + " §7wurde geprüft und §cabgelehnt§7.");
            }
            m.openAdminReportsGui(player);
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!m.waitingForCustomReason.contains(player.getUniqueId())) return;
        event.setCancelled(true);
        m.waitingForCustomReason.remove(player.getUniqueId());

        String customReason = "OTHER: " + event.getMessage();
        String targetName = m.pendingTargetName.remove(player.getUniqueId());
        UUID targetUuid = m.pendingTargetUuid.remove(player.getUniqueId());
        if (targetName != null && targetUuid != null) {
            Bukkit.getScheduler().runTask(m.plugin, () ->
                    m.createReport(player, targetName, targetUuid, customReason));
        }
    }

    @EventHandler
    public void onAdminJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("report.admin")) return;
        ConfigurationSection section = m.reportConfig.getConfigurationSection("reports");
        if (section == null) return;

        long openCount = section.getKeys(false).stream()
                .filter(id -> "OPEN".equals(section.getString(id + ".status")))
                .count();
        if (openCount > 0) {
            player.sendMessage(ReportManager.PREFIX + "Du hast aktuell §e" + openCount + " §7offene Reports. Nutze §e/reports§7.");
        }
    }

    private void notifyReporter(String reporterUuidStr, String message) {
        if (reporterUuidStr == null) return;
        Player reporter = Bukkit.getPlayer(UUID.fromString(reporterUuidStr));
        if (reporter != null && reporter.isOnline()) {
            reporter.sendMessage(message);
        }
    }
}
