package com.sparkbridge.plugin;


import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public class CryptoUtil {
    private final SecretKeySpec keySpec;
    private final IvParameterSpec ivSpec;

    public CryptoUtil(String password) throws Exception {
        // 1. 取密码大写 MD5
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] hash = md.digest(password.toUpperCase().getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            hexString.append(String.format("%02x", b));
        }
        String md5 = hexString.toString();

        // 2. 前16位为 Key，后16位为 IV
        this.keySpec = new SecretKeySpec(md5.substring(0, 16).getBytes(), "AES");
        this.ivSpec = new IvParameterSpec(md5.substring(16, 32).getBytes());
    }

    public String encrypt(String data) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding"); // PKCS5 在 AES 中与 PKCS7 通用
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
        byte[] encrypted = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(encrypted);
    }

    public String decrypt(String base64Data) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
        byte[] decoded = Base64.getDecoder().decode(base64Data);
        return new String(cipher.doFinal(decoded), StandardCharsets.UTF_8);
    }
}