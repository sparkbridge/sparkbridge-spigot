package com.sparkbridge.plugin;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.logging.Level; // 导入 Level

public class MySocketServer extends WebSocketServer {

    private final MyPlugin plugin;

    private static final String AUTH_SUCCESS = "AUTHENTICATED";

    public MySocketServer(int port, MyPlugin plugin) {
        super(new InetSocketAddress(port));
        this.plugin = plugin;
    }


    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        // 1. 生成随机挑战码并存入连接的 Attachment 中
        String challenge = UUID.randomUUID().toString().substring(0, 14);
        conn.setAttachment(challenge);

        // 2. 发送挑战包 (明文)
        JsonObject challengePack = new JsonObject();
        challengePack.addProperty("type", "pack");
        challengePack.addProperty("cause", "auth_challenge");
        JsonObject params = new JsonObject();
        params.addProperty("challenge", challenge);
        params.addProperty("v", "1.1.0");
        challengePack.add("params", params);

        conn.send(challengePack.toString());
        plugin.getLogger().info("[WS] 新连接 " + conn.getRemoteSocketAddress() + "，已发送挑战码。");
    }

    @Override
    public void onMessage(WebSocket conn, String message) {
        try {
            JsonObject json = JsonParser.parseString(message).getAsJsonObject();
            Object state = conn.getAttachment();

            // --- 状态一：处理握手验证 (明文阶段) ---
            if (state instanceof String && !state.equals(AUTH_SUCCESS)) {
                String challenge = (String) state;
                if (json.has("action") && json.get("action").getAsString().equals("auth_verify")) {
                    handleAuthVerify(conn, challenge, json.getAsJsonObject("params"));
                } else {
                    // 【错误规范】未授权访问：未完成握手就尝试发送业务指令
                    sendError(conn, "unauthorized_access", "未完成安全握手，拒绝执行指令！");
                    conn.close(); // 对于越权行为，直接强制断开连接更安全
                }
                return;
            }

            // --- 状态二：全加密模式 (加密阶段) ---
            if (AUTH_SUCCESS.equals(state)) {
                if (json.has("type") && json.get("type").getAsString().equals("encrypted")) {
                    try {
                        String rawBase64 = json.getAsJsonObject("params").get("raw").getAsString();
                        String decrypted = plugin.getCrypto().decrypt(rawBase64);
                        JsonObject pack = JsonParser.parseString(decrypted).getAsJsonObject();

                        if (pack.has("cause") && pack.get("cause").getAsString().equals("heartbeat")) {
                            long clientTime = pack.getAsJsonObject("params").get("time").getAsLong();
                            // 你可以选择在这里记录该客户端最后一次发包的时间，用于清理死连接
                            // 例如：conn.setAttachment(AUTH_SUCCESS + "_" + System.currentTimeMillis());
                            // 目前我们只需要默默吸收它，防止连接断开即可。
                            return; // 直接返回，不再往下传递
                        }

                        // 解密成功，向下传递给业务逻辑
                        handleAction(conn, JsonParser.parseString(decrypted).getAsJsonObject());
                    } catch (Exception e) {
                        // 【错误规范】解密失败：数据包格式可能正确，但 AES 密钥无法解密内容
                        sendError(conn, "decodefailed", "密匙不匹配，无法解密数据包！");
                    }
                } else {
                    // 【错误规范】非法请求：握手成功后仍发送明文包
                    sendError(conn, "invalidrequest", "安全模式已激活，拒绝接收明文数据！");
                }
            }
        } catch (Exception e) {
            // 如果连最基本的 JSON 解析都失败了，也归类为解码失败
            sendError(conn, "decodefailed", "非法的 JSON 格式数据！");
        }
    }

    private void handleAuthVerify(WebSocket conn, String expectedChallenge, JsonObject params) {
        try {
            String payload = params.get("payload").getAsString();
            String decrypted = plugin.getCrypto().decrypt(payload);

            if (expectedChallenge.equals(decrypted)) {
                // 验证成功，升级协议
                conn.setAttachment(AUTH_SUCCESS);

                JsonObject result = new JsonObject();
                result.addProperty("type", "pack");
                result.addProperty("cause", "auth_result");
                JsonObject p = new JsonObject();
                p.addProperty("status", "success");
                p.addProperty("mode", "full_encryption_enabled");
                result.add("params", p);

                conn.send(result.toString());
                plugin.getLogger().info("[WS] 客户端 " + conn.getRemoteSocketAddress() + " 认证成功，进入全加密模式。");
            } else {
                // 【错误规范】认证失败：响应不匹配，服务器强制断开连接
                sendError(conn, "auth_failed", "挑战响应码不匹配！");
                conn.close();
            }
        } catch (Exception e) {
            // 客户端发来的验证包无法被解密（密码错误），直接归类为解码失败并断开
            sendError(conn, "decodefailed", "密匙不匹配，无法解密验证包！");
            conn.close();
        }
    }

    // sendError 方法保持原样，完美契合你的 JSON 格式要求
    private void sendError(WebSocket conn, String cause, String msg) {
        JsonObject err = new JsonObject();
        err.addProperty("type", "pack");
        err.addProperty("cause", cause); // 这里会填入你规定的四种 cause
        JsonObject p = new JsonObject();
        p.addProperty("msg", msg);
        err.add("params", p);
        conn.send(err.toString());
    }
    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        plugin.getLogger().info("[WS] 连接关闭: " + conn.getRemoteSocketAddress());
    }


    @Override
    public void onError(WebSocket conn, Exception ex) {
        // 替换 ex.printStackTrace(); 为服务端标准错误日志输出
        plugin.getLogger().log(Level.SEVERE, "[WS] 发生错误", ex);
    }

    @Override
    public void onStart() {
        plugin.getLogger().info("[WS] WebSocket 服务器已在端口 " + getAddress().getPort() + " 成功启动！");
    }

    private void handleAction(WebSocket conn, JsonObject pack) {
        if (pack.get("action").getAsString().equals("runcmdrequest")) {
            String cmd = pack.getAsJsonObject("params").get("cmd").getAsString();
            int id = pack.getAsJsonObject("params").get("id").getAsInt();

            // 在主线程执行命令
            Bukkit.getScheduler().runTask(plugin, () -> {
                boolean success = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);

                JsonObject feedback = new JsonObject();
                feedback.addProperty("type", "pack");
                feedback.addProperty("cause", "runcmdfeedback");
                JsonObject params = new JsonObject();
                params.addProperty("id", id);
                params.addProperty("result", success ? "Command executed" : "Failed");
                feedback.add("params", params);

                sendPack(conn, feedback);
            });
        }
    }

    // 注意：broadcastPack 应该只给已认证的连接发送
    public void broadcastPack(JsonObject pack) {
        try {
            String encrypted = wrapEncrypted(pack.toString());
            for (WebSocket conn : getConnections()) {
                if (AUTH_SUCCESS.equals(conn.getAttachment())) {
                    conn.send(encrypted);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendPack(WebSocket conn, JsonObject pack) {
        try {
            conn.send(wrapEncrypted(pack.toString()));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String wrapEncrypted(String rawJson) throws Exception {
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("type", "encrypted");
        JsonObject params = new JsonObject();
        params.addProperty("mode", "aes_cbc_pck7padding");
        params.addProperty("raw", plugin.getCrypto().encrypt(rawJson));
        wrapper.add("params", params);
        return wrapper.toString();
    }


}