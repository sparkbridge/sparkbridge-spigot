package com.sparkbridge.plugin;

import com.google.gson.JsonObject;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
public class EventListener implements Listener {

    private final MyPlugin plugin;

    public EventListener(MyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        pack.addProperty("cause", "join");

        JsonObject params = new JsonObject();
        params.addProperty("sender", event.getPlayer().getName());
        params.addProperty("xuid", ""); // Spigot默认不提供XUID，可填空或UUID
        params.addProperty("ip", event.getPlayer().getAddress().getAddress().getHostAddress());

        pack.add("params", params);
        plugin.getWsServer().broadcastPack(pack);
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        pack.addProperty("cause", "cmd");

        JsonObject params = new JsonObject();
        params.addProperty("sender", event.getPlayer().getName());
        params.addProperty("cmd", event.getMessage());

        pack.add("params", params);
        plugin.getWsServer().broadcastPack(pack);
    }

    // 同样逻辑编写 onQuit (cause: left) 和 onEntityDeath (cause: mobdie)
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        pack.addProperty("cause", "left");

        JsonObject params = new JsonObject();
        params.addProperty("sender", event.getPlayer().getName());
        params.addProperty("xuid", ""); // 预留留空

        pack.add("params", params);
        plugin.getWsServer().broadcastPack(pack);
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        org.bukkit.entity.LivingEntity entity = event.getEntity();

        // 判断条件：必须是玩家，或者是拥有自定义命名（命名牌）的生物
        boolean isPlayer = entity instanceof org.bukkit.entity.Player;
        boolean hasCustomName = entity.getCustomName() != null;

        if (!isPlayer && !hasCustomName) {
            return; // 既不是玩家也没有命名牌，直接忽略
        }

        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        pack.addProperty("cause", "mobdie");

        JsonObject params = new JsonObject();
        // 实体类型 (例如: PLAYER, ZOMBIE)
        params.addProperty("mobtype", entity.getType().name());
        // 实体名称 (玩家名或命名牌名称)
        params.addProperty("mobname", entity.getName());

        // 默认伤害来源信息
        int dmcase = 0;
        String dmname = "";
        String srctype = "";
        String srcname = "";

        // 获取该实体最后一次受到的伤害事件
        org.bukkit.event.entity.EntityDamageEvent damageEvent = entity.getLastDamageCause();
        if (damageEvent != null) {
            dmname = damageEvent.getCause().name(); // 伤害类型 (例如: FALL, ENTITY_ATTACK)
            dmcase = damageEvent.getCause().ordinal(); // 用枚举顺序作为伤害源ID

            // 如果是被其他实体（比如玩家或怪物）攻击致死
            if (damageEvent instanceof org.bukkit.event.entity.EntityDamageByEntityEvent) {
                org.bukkit.entity.Entity damager = ((org.bukkit.event.entity.EntityDamageByEntityEvent) damageEvent).getDamager();
                srctype = damager.getType().name();
                srcname = damager.getName();
            }
        }

        params.addProperty("dmcase", dmcase);
        params.addProperty("dmname", dmname);
        params.addProperty("srctype", srctype);
        params.addProperty("srcname", srcname);

        // 死亡坐标
        JsonObject pos = new JsonObject();
        org.bukkit.Location loc = entity.getLocation();
        pos.addProperty("x", loc.getX());
        pos.addProperty("y", loc.getY());
        pos.addProperty("z", loc.getZ());
        params.add("pos", pos);

        pack.add("params", params);
        plugin.getWsServer().broadcastPack(pack);
    }
    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        // 这里我使用 "chat" 作为 cause，比较符合常规逻辑
        pack.addProperty("cause", "chat");

        JsonObject params = new JsonObject();
        params.addProperty("sender", event.getPlayer().getName());
        params.addProperty("msg", event.getMessage());

        pack.add("params", params);

        // AsyncPlayerChatEvent 本身就在异步线程触发，
        // 直接调用 WebSocket 广播非常安全且性能极佳！
        plugin.getWsServer().broadcastPack(pack);
    }
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        org.bukkit.entity.Player target = event.getEntity();

        JsonObject pack = new JsonObject();
        pack.addProperty("type", "pack");
        pack.addProperty("cause", "die");

        JsonObject params = new JsonObject();
        params.addProperty("target", target.getName());

        // 判断是否有击杀者 (玩家)
        org.bukkit.entity.Player killer = target.getKiller();
        if (killer != null) {
            params.addProperty("source", killer.getName());
            params.addProperty("cause_name", "Killed By Other Player");
        } else {
            // 如果是被怪物打死、摔死、烧死等
            params.addProperty("source", "Environment/Mob");
            // 获取游戏原生的死亡提示消息，例如 "WangYneos fell from a high place"
            params.addProperty("cause_name", event.getDeathMessage());
        }

        // 按照你协议的字段保留
        params.addProperty("causecode", "114514");

        pack.add("params", params);
        plugin.getWsServer().broadcastPack(pack);
    }
}