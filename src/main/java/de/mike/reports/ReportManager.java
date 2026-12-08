package de.mike.reports;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ReportManager implements CommandExecutor, Listener {

    private static final String PREFIX = "§cOpsucht>> §7";
    private final ReportPlugin plugin;
    private final File reportFile;
    private final YamlConfiguration reportConfig;

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final Map<String, UUID> uuidCache = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingTargetName = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pendingTargetUuid = new ConcurrentHashMap<>();
    private final Set<UUID> waitingForCustomReason = ConcurrentHashMap.newKeySet();

    public ReportManager(ReportPlugin plugin) {
        this.plugin = plugin;
        this.reportFile = new File(plugin.getDataFolder(), "reports.yml");
        if (!reportFile.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                reportFile.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        this.reportConfig = YamlConfiguration.loadConfiguration(reportFile);
    }

    private void saveReports() {
        try {
            reportConfig.save(reportFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) return true;

        if (command.getName().equalsIgnoreCase("reports")) {
            if (!player.hasPermission("report.admin")) {
                player.sendMessage(PREFIX + "§cDazu hast du keine Rechte!");
                return true;
            }
            openAdminReportsGui(player);
            return true;
        }

        if (args.length == 0) {
            openPlayerSelectGui(player);
            return true;
        }

        String targetName = args[0];
        Player onlineTarget = Bukkit.getPlayerExact(targetName);
        if (onlineTarget != null) {
            pendingTargetName.put(player.getUniqueId(), onlineTarget.getName());
            pendingTargetUuid.put(player.getUniqueId(), onlineTarget.getUniqueId());
            openReasonGui(player, onlineTarget.getName());
            return true;
        }

        player.sendMessage(PREFIX + "Suche Spieler §e" + targetName + "§7...");
        resolveOfflineUuidAsync(player, targetName);
        return true;
    }

    private void resolveOfflineUuidAsync(Player reporter, String targetName) {
        String cacheKey = targetName.toLowerCase();
        if (uuidCache.containsKey(cacheKey)) {
            pendingTargetName.put(reporter.getUniqueId(), targetName);
            pendingTargetUuid.put(reporter.getUniqueId(), uuidCache.get(cacheKey));
            openReasonGui(reporter, targetName);
            return;
        }

        boolean isBedrock = targetName.startsWith(".");
        String cleanName = isBedrock ? targetName.substring(1) : targetName;
        String edition = isBedrock ? "BEDROCK" : "JAVA";
        String url = "https://mc-api.io" + cleanName + "/" + edition;

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() != 200 || !response.body().contains("\"uuid\"")) {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            reporter.sendMessage(PREFIX + "§cSpieler §e" + targetName + " §cwurde nicht gefunden!"));
                    return;
                }

                String uuidStr = response.body().split("\"uuid\"\\s*:\\s*\"")[1].split("\"")[0];
                UUID resolvedUuid = UUID.fromString(uuidStr);
                uuidCache.put(cacheKey, resolvedUuid);

                Bukkit.getScheduler().runTask(plugin, () -> {
                    pendingTargetName.put(reporter.getUniqueId(), targetName);
                    pendingTargetUuid.put(reporter.getUniqueId(), resolvedUuid);
                    openReasonGui(reporter, targetName);
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        reporter.sendMessage(PREFIX + "§cFehler bei der Spieler-Abfrage über mc-api.io!"));
            }
        });
    }

    private void openPlayerSelectGui(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, "§cReport §8| §7Spieler wählen");
        for (Player online : Bukkit.getOnlinePlayers()) {
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(online);
                meta.setDisplayName("§e" + online.getName());
                meta.setLore(List.of("§7Klicke, um §e" + online.getName() + " §7zu melden."));
                skull.setItemMeta(meta);
            }
            inv.addItem(skull);
        }
        player.openInventory(inv);
    }

    private void openReasonGui(Player player, String targetName) {
        Inventory inv = Bukkit.createInventory(null, 27, "§cGrund für §e" + targetName);
        inv.setItem(10, createItem(Material.IRON_SWORD, "§cCHEATING", "§7Verdacht auf Cheats/Hacks"));
        inv.setItem(11, createItem(Material.PAPER, "§cINSULT", "§7Beleidigung / Toxisches Verhalten"));
        inv.setItem(12, createItem(Material.COMMAND_BLOCK, "§cBUGUSING", "§7Ausnutzen von Bugs"));
        inv.setItem(14, createItem(Material.TNT, "§cGRIEFING", "§7Zerstörung von Bauwerken"));
        inv.setItem(15, createItem(Material.BOOK, "§cSPAM", "§7Chat-Spam / Werbung"));
        inv.setItem(16, createItem(Material.NAME_TAG, "§cOTHER", "§7Sonstiges (Freitext im Chat eingeben)"));
        player.openInventory(inv);
    }

    private void openAdminReportsGui(Player admin) {
        Inventory inv = Bukkit.createInventory(null, 54, "§cOffene Reports");
        ConfigurationSection section = reportConfig.getConfigurationSection("reports");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                if (!"OPEN".equals(section.getString(id + ".status", "OPEN"))) continue;

                String reported = section.getString(id + ".reportedName");
                String reporter = section.getString(id + ".reporterName");
                String reason = section.getString(id + ".reason");
                String time = section.getString(id + ".createdAt");

                inv.addItem(createItem(
                        Material.REDSTONE_BLOCK,
                        "§c#" + id + " §8| §e" + reported,
                        "§7Gemeldet von: §f" + reporter,
                        "§7Grund: §c" + reason,
                        "§7Zeit: §f" + time,
                        "",
                        "§aLinksklick: §7Als berechtigt abschließen",
                        "§cRechtsklick: §7Report ablehnen"
                ));
            }
        }
        admin.openInventory(inv);
    }

    private void createReport(Player reporter, String targetName, UUID targetUuid, String reason) {
        String id = String.valueOf(System.currentTimeMillis()).substring(7);
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));

        String path = "reports." + id;
        reportConfig.set(path + ".reporterUuid", reporter.getUniqueId().toString());
        reportConfig.set(path + ".reporterName", reporter.getName());
        reportConfig.set(path + ".reportedUuid", targetUuid.toString());
        reportConfig.set(path + ".reportedName", targetName);
        reportConfig.set(path + ".reason", reason);
        reportConfig.set(path + ".status", "OPEN");
        reportConfig.set(path + ".createdAt", time);
        saveReports();

        reporter.sendMessage(PREFIX + "§aDein Report wurde aufgenommen.");

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.hasPermission("report.admin")) {
                staff.sendMessage(PREFIX + "§e" + targetName + " §7wurde gemeldet von §e" + reporter.getName() + " §7(Grund: §c" + reason + "§7)");
                staff.sendMessage(PREFIX + "Verwende §e/reports§7, um offene Reports zu verwalten.");
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

