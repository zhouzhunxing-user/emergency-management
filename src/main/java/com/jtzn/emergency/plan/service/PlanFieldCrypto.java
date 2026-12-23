package com.jtzn.emergency.plan.service;

import com.jtzn.emergency.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 预案敏感字段加解密与脱敏工具：基于 JDK 标准 AES-256-GCM（随机 12 字节 IV + Base64 编码）。
 */
@Slf4j
@Component
public class PlanFieldCrypto {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final String DEFAULT_SEED = "jtzn-emergency-plan-field-local-default-seed-v1";

    private final SecretKeySpec keySpec;
    private final SecureRandom secureRandom = new SecureRandom();
    private static final AtomicBoolean DEFAULT_WARNED = new AtomicBoolean(false);

    public PlanFieldCrypto(@Value("${emergency.security.plan-field-key:}") String configuredKey) {
        String seed;
        if (StringUtils.hasText(configuredKey)) {
            seed = configuredKey.strip();
        } else {
            seed = DEFAULT_SEED;
            if (DEFAULT_WARNED.compareAndSet(false, true)) {
                log.warn("未配置 emergency.security.plan-field-key，已使用本地默认密钥派生种子（生产环境请务必配置独立密钥）");
            }
        }
        this.keySpec = deriveKey(seed);
    }

    /**
     * 加密明文文本，返回 Base64(12B IV + GCM 密文与认证标签)。
     */
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(IV_LENGTH + cipherBytes.length);
            buffer.put(iv);
            buffer.put(cipherBytes);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw new ServiceException("敏感字段加密失败：" + ex.getMessage());
        }
    }

    /**
     * 解密由 {@link #encrypt(String)} 生成的 Base64 密文。
     */
    public String decrypt(String cipherText) {
        if (!StringUtils.hasText(cipherText)) {
            return "";
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(cipherText);
            if (decoded.length <= IV_LENGTH) {
                throw new IllegalArgumentException("密文长度不合法");
            }
            byte[] iv = new byte[IV_LENGTH];
            byte[] cipherBytes = new byte[decoded.length - IV_LENGTH];
            System.arraycopy(decoded, 0, iv, 0, IV_LENGTH);
            System.arraycopy(decoded, IV_LENGTH, cipherBytes, 0, cipherBytes.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new ServiceException("敏感字段解密失败");
        }
    }

    /**
     * 文本脱敏展示：保留首尾字符、中间打码，并按最大长度截断。
     */
    public String maskText(String plainText, int maxLen) {
        if (!StringUtils.hasText(plainText)) {
            return "";
        }
        String text = plainText.strip();
        String masked;
        int len = text.length();
        if (len == 1) {
            masked = "*";
        } else if (len == 2) {
            masked = text.charAt(0) + "*";
        } else if (len <= 6) {
            masked = text.charAt(0) + "***" + text.charAt(len - 1);
        } else {
            int head = Math.min(3, len / 4);
            int tail = Math.min(2, len / 5);
            masked = text.substring(0, head) + "****" + text.substring(len - tail);
        }
        if (maxLen > 0 && masked.length() > maxLen) {
            return masked.substring(0, maxLen);
        }
        return masked;
    }

    private static SecretKeySpec deriveKey(String seed) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = digest.digest(seed.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, ALGORITHM);
        } catch (Exception ex) {
            throw new IllegalStateException("初始化 AES-256-GCM 密钥失败", ex);
        }
    }
}
