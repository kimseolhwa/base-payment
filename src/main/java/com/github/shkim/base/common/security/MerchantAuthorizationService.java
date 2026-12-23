package com.github.shkim.base.common.security;

import com.github.shkim.base.common.exception.MerchantAuthorizationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * 인증된 가맹점과 요청 리소스의 소유 가맹점이 같은지 검증.
 */
@Service
public class MerchantAuthorizationService {

    public void verifyMerchant(String requestedMerchantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !requestedMerchantId.equals(authentication.getName())) {
            throw new MerchantAuthorizationException("인증된 가맹점과 요청 가맹점이 일치하지 않습니다.");
        }
    }
}
