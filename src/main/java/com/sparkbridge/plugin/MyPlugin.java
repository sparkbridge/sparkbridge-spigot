package com.sparkbridge.plugin;


import org.bukkit.plugin.java.JavaPlugin;

public class MyPlugin extends JavaPlugin {
    private MySocketServer wsServer;
    private CryptoUtil crypto;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        try {
            String password = getConfig().getString("websocket.password", "default");
            this.crypto = new CryptoUtil(password);

            int port = getConfig().getInt("websocket.port", 8887);
            this.wsServer = new MySocketServer(port, this);
            this.wsServer.start();

            // 注册事件监听器
            getServer().getPluginManager().registerEvents(new EventListener(this), this);

            getLogger().info("BDSocket 框架已启动，加密已就绪。");
        } catch (Exception e) {
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    public MySocketServer getWsServer() { return wsServer; }
    public CryptoUtil getCrypto() { return crypto; }

    @Override
    public void onDisable() {
        if (wsServer != null) {
            try { wsServer.stop(1000); } catch (InterruptedException e) { e.printStackTrace(); }
        }
    }
}