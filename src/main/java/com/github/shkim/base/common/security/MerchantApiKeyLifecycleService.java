package com.github.shkim.base.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 가맹점 API 키의 발급, 교체 유예, 폐기와 감사 이력을 하나의 트랜잭션으로 관리한다.
 * 관리자 인증 경계가 별도로 마련되기 전까지 외부 Controller에는 노출하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MerchantApiKeyLifecycleService {

    private static final Duration MIN_VALIDITY = Duration.ofMinutes(1);
    private static final Duration MAX_VALIDITY = Duration.ofDays(365);
    private static final Duration MAX_GRACE_PERIOD = Duration.ofHours(24);

    private final MerchantMapper merchantMapper;
    private final ApiKeyGenerator apiKeyGenerator;
    private final ApiKeyHasher apiKeyHasher;
    private final Clock apiKeyClock;

    @Transactional
    public IssuedApiKey issue(String merchantId, Duration validity) {
        validateValidity(validity);
        if (merchantMapper.existsActiveMerchant(merchantId) != 1) {
            throw new IllegalArgumentException("활성 가맹점을 찾을 수 없습니다.");
        }

        LocalDateTime now = LocalDateTime.now(apiKeyClock);
        return issueInternal(merchantId, validity, now, "initial issue");
    }

    @Transactional
    public IssuedApiKey rotate(String merchantId,
                               String currentKeyId,
                               Duration newKeyValidity,
                               Duration gracePeriod) {
        validateValidity(newKeyValidity);
        validateGracePeriod(gracePeriod);

        LocalDateTime now = LocalDateTime.now(apiKeyClock);
        MerchantApiKey currentKey = merchantMapper.selectApiKeyForUpdate(currentKeyId, merchantId);
        if (currentKey == null
                || currentKey.getStatus() != ApiKeyStatus.ACTIVE
                || !currentKey.getExpiresAt().isAfter(now)) {
            throw new IllegalStateException("교체할 수 있는 활성 API 키가 아닙니다.");
        }

        // 새 키 저장과 기존 키의 유예 전환은 같은 트랜잭션에서 원자적으로 처리한다.
        IssuedApiKey replacement = issueInternal(merchantId, newKeyValidity, now, "rotation replacement");
        LocalDateTime graceExpiresAt = earlierOf(now.plus(gracePeriod), currentKey.getExpiresAt());
        if (merchantMapper.transitionToGrace(
                currentKeyId, merchantId, graceExpiresAt, replacement.keyId()) != 1) {
            throw new IllegalStateException("기존 API 키를 유예 상태로 전환하지 못했습니다.");
        }
        recordEvent(
                currentKeyId,
                merchantId,
                "ROTATED",
                "replacedBy=" + replacement.keyId(),
                now);
        return replacement;
    }

    @Transactional
    public void revoke(String merchantId, String keyId, ApiKeyRevocationReason reason) {
        if (reason == null) {
            throw new IllegalArgumentException("API 키 폐기 사유는 필수입니다.");
        }
        LocalDateTime now = LocalDateTime.now(apiKeyClock);
        if (merchantMapper.revokeApiKey(keyId, merchantId, now) != 1) {
            throw new IllegalStateException("폐기할 수 있는 API 키가 아닙니다.");
        }

        // 감사 이력에는 키 원문이나 자유 입력 문자열을 남기지 않고 정해진 사유 코드만 기록한다.
        recordEvent(keyId, merchantId, "REVOKED", reason.name(), now);
    }

    private IssuedApiKey issueInternal(String merchantId,
                                       Duration validity,
                                       LocalDateTime now,
                                       String eventDetail) {
        String rawApiKey = apiKeyGenerator.generate();
        String keyId = "KEY_" + UUID.randomUUID().toString().replace("-", "");
        LocalDateTime expiresAt = now.plus(validity);
        MerchantApiKey apiKey = MerchantApiKey.active(
                keyId, merchantId, apiKeyHasher.hash(rawApiKey), now, expiresAt);
        if (merchantMapper.insertApiKey(apiKey) != 1) {
            throw new IllegalStateException("API 키 발급 정보를 저장하지 못했습니다.");
        }
        recordEvent(keyId, merchantId, "ISSUED", eventDetail, now);
        return new IssuedApiKey(keyId, rawApiKey, expiresAt);
    }

    private void validateValidity(Duration validity) {
        if (validity == null || validity.compareTo(MIN_VALIDITY) < 0 || validity.compareTo(MAX_VALIDITY) > 0) {
            throw new IllegalArgumentException("API 키 유효기간은 1분 이상 365일 이하여야 합니다.");
        }
    }

    private void validateGracePeriod(Duration gracePeriod) {
        if (gracePeriod == null || gracePeriod.isNegative() || gracePeriod.compareTo(MAX_GRACE_PERIOD) > 0) {
            throw new IllegalArgumentException("교체 유예기간은 0시간 이상 24시간 이하여야 합니다.");
        }
    }

    private LocalDateTime earlierOf(LocalDateTime first, LocalDateTime second) {
        return first.isBefore(second) ? first : second;
    }

    private void recordEvent(String keyId,
                             String merchantId,
                             String eventType,
                             String eventDetail,
                             LocalDateTime eventAt) {
        if (merchantMapper.insertApiKeyEvent(
                keyId, merchantId, eventType, eventDetail, eventAt) != 1) {
            throw new IllegalStateException("API 키 변경 이력을 저장하지 못했습니다.");
        }
    }
}
