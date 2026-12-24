package com.github.shkim.base.common.crypto;

import com.github.shkim.base.common.config.KmsKeyLoader;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * KMS 로더의 모의 키 소재를 이용한 카드정보 AES-256-GCM 암복호화.
 * 운영 환경에서 평문 키 소재를 애플리케이션 메모리에 보관하지 않는 KMS 연동 필요.
 */
@Service
public class AesGcmCryptoService implements CryptoService {

    private static final String PREFIX = "v1:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String encrypt(String domain, String plainText) {
        if (!StringUtils.hasText(plainText)) {
            return plainText;
        }

        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key(domain), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            byte[] payload = ByteBuffer.allocate(iv.length + cipherText.length)
                    .put(iv)
                    .put(cipherText)
                    .array();
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("데이터 암호화에 실패했습니다.", e);
        }
    }

    @Override
    public String decrypt(String domain, String encryptedText) {
        if (!StringUtils.hasText(encryptedText) || !encryptedText.startsWith(PREFIX)) {
            return encryptedText;
        }

        try {
            byte[] payload = Base64.getDecoder().decode(encryptedText.substring(PREFIX.length()));
            byte[] iv = Arrays.copyOfRange(payload, 0, IV_LENGTH);
            byte[] cipherText = Arrays.copyOfRange(payload, IV_LENGTH, payload.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key(domain), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("데이터 복호화에 실패했습니다.", e);
        }
    }

    private SecretKeySpec key(String domain) throws Exception {
        // 다른 업무 데이터와의 키 공유 방지를 위한 도메인별 키 소재 분리
        String keyMaterial = KmsKeyLoader.KEY_CACHE.get(domain);
        if (!StringUtils.hasText(keyMaterial)) {
            throw new IllegalStateException("KMS Key not found for domain: " + domain);
        }

        byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                .digest(keyMaterial.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
