package com.github.shkim.base.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

/**
 * 요청의 원격 주소와 신뢰 프록시 목록을 기준으로 실제 클라이언트 IP를 결정한다.
 * 신뢰하지 않는 원격 주소가 보낸 전달 헤더는 위조 가능성이 있으므로 사용하지 않는다.
 */
@Component
public class ClientIpResolver {

    private final List<CidrRange> trustedProxies;

    public ClientIpResolver(@Value("${network.trusted-proxies:}") String trustedProxyCidrs) {
        this.trustedProxies = Arrays.stream(trustedProxyCidrs.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(CidrRange::parse)
                .toList();
    }

    /**
     * 프록시 체인을 가장 가까운 프록시부터 역순으로 확인해 첫 비신뢰 주소를 반환한다.
     */
    public String resolve(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        if (!isTrusted(remoteAddress)) {
            // 직접 연결한 클라이언트가 전달 헤더를 임의로 넣어도 원격 주소만 신뢰한다.
            return remoteAddress;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (!StringUtils.hasText(forwardedFor)) {
            return remoteAddress;
        }

        String[] chain = forwardedFor.split(",");
        String resolved = remoteAddress;
        // 오른쪽은 현재 서버에 가까운 프록시, 왼쪽은 원본 클라이언트에 가까운 주소다.
        for (int index = chain.length - 1; index >= 0; index--) {
            String candidate = chain[index].trim();
            if (!isIpLiteral(candidate)) {
                continue;
            }
            resolved = candidate;
            if (!isTrusted(candidate)) {
                return candidate;
            }
        }
        return resolved;
    }

    private boolean isTrusted(String address) {
        return isIpLiteral(address) && trustedProxies.stream().anyMatch(range -> range.contains(address));
    }

    private static boolean isIpLiteral(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        return value.matches("[0-9.]+") || value.matches("[0-9a-fA-F:.]+");
    }

    private record CidrRange(byte[] network, int prefixLength) {

        /**
         * 설정 오류를 애플리케이션 기동 시점에 발견할 수 있도록 CIDR을 즉시 검증한다.
         */
        private static CidrRange parse(String cidr) {
            String[] parts = cidr.split("/", 2);
            try {
                byte[] address = InetAddress.getByName(parts[0]).getAddress();
                int prefix = parts.length == 2 ? Integer.parseInt(parts[1]) : address.length * 8;
                if (prefix < 0 || prefix > address.length * 8) {
                    throw new IllegalArgumentException("유효하지 않은 신뢰 프록시 CIDR입니다: " + cidr);
                }
                return new CidrRange(address, prefix);
            } catch (UnknownHostException | NumberFormatException e) {
                throw new IllegalArgumentException("유효하지 않은 신뢰 프록시 CIDR입니다: " + cidr, e);
            }
        }

        private boolean contains(String candidate) {
            try {
                byte[] address = InetAddress.getByName(candidate).getAddress();
                if (address.length != network.length) {
                    return false;
                }
                int fullBytes = prefixLength / 8;
                int remainingBits = prefixLength % 8;
                for (int index = 0; index < fullBytes; index++) {
                    if (address[index] != network[index]) {
                        return false;
                    }
                }
                if (remainingBits == 0) {
                    return true;
                }
                int mask = 0xFF << (8 - remainingBits);
                return (address[fullBytes] & mask) == (network[fullBytes] & mask);
            } catch (UnknownHostException e) {
                return false;
            }
        }
    }
}
