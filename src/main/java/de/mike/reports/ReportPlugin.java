package de.mike.reports;

import org.bukkit.plugin.java.JavaPlugin;

public class ReportPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        ReportManager manager = new ReportManager(this);
        getCommand("report").setExecutor(manager);
        getCommand("reports").setExecutor(manager);
        getServer().getPluginManager().registerEvents(new ReportListener(manager), this);
    }
}
