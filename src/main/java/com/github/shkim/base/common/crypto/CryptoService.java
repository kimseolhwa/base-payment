package com.github.shkim.base.common.crypto;

/**
 * 도메인 키 기반 암복호화 경계.
 */
public interface CryptoService {

    String encrypt(String domain, String plainText);

    String decrypt(String domain, String encryptedText);
}
