package com.exammate.backend.security;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/**
 * Resolves the client IP address safely without trusting spoofed X-Forwarded-For headers
 * unless the immediate TCP peer (remoteAddr) matches an explicitly configured trusted proxy/CIDR.
 */
public class ClientIpResolver {

    private final List<IpMatcher> trustedProxyMatchers;

    public ClientIpResolver(List<String> trustedProxies) {
        List<IpMatcher> matchers = new ArrayList<>();
        if (trustedProxies != null) {
            for (String entry : trustedProxies) {
                IpMatcher matcher = IpMatcher.parse(entry);
                if (matcher != null) {
                    matchers.add(matcher);
                }
            }
        }
        this.trustedProxyMatchers = List.copyOf(matchers);
    }

    public String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = normalizeIp(request.getRemoteAddr());
        if (remoteAddr == null) {
            return "unknown";
        }

        if (trustedProxyMatchers.isEmpty() || !isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return remoteAddr;
        }

        // Walk right-to-left so client-injected left-side entries cannot spoof the proxy chain.
        String[] parts = forwardedFor.split(",");
        for (int i = parts.length - 1; i >= 0; i--) {
            String candidate = normalizeIp(parts[i]);
            if (candidate == null) {
                continue;
            }
            if (!isTrustedProxy(candidate)) {
                return candidate;
            }
        }

        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        InetAddress address = parseAddress(ip);
        if (address == null) {
            return false;
        }
        for (IpMatcher matcher : trustedProxyMatchers) {
            if (matcher.matches(address)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeIp(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        // Strip optional brackets around IPv6 literal or IPv4:port suffix
        if (trimmed.startsWith("[") && trimmed.contains("]")) {
            trimmed = trimmed.substring(1, trimmed.indexOf(']'));
        } else if (trimmed.chars().filter(ch -> ch == ':').count() == 1) {
            int colon = trimmed.indexOf(':');
            trimmed = trimmed.substring(0, colon);
        }
        InetAddress addr = parseAddress(trimmed);
        return addr != null ? addr.getHostAddress() : null;
    }

    private static InetAddress parseAddress(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        // Only accept literal IP addresses to prevent DNS lookups inside request handling
        if (!isIpLiteral(ip)) {
            return null;
        }
        try {
            return InetAddress.getByName(ip);
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private static boolean isIpLiteral(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean valid = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F')
                    || c == '.'
                    || c == ':';
            if (!valid) {
                return false;
            }
        }
        return value.indexOf('.') >= 0 || value.indexOf(':') >= 0;
    }

    private record IpMatcher(byte[] networkBytes, int prefixLength) {

        static IpMatcher parse(String spec) {
            if (spec == null || spec.isBlank()) {
                return null;
            }
            String trimmed = spec.trim();
            int slash = trimmed.indexOf('/');
            String ipPart = slash >= 0 ? trimmed.substring(0, slash).trim() : trimmed;
            InetAddress address = parseAddress(ipPart);
            if (address == null) {
                return null;
            }
            byte[] bytes = address.getAddress();
            int maxBits = bytes.length * 8;
            int prefix = maxBits;
            if (slash >= 0) {
                try {
                    prefix = Integer.parseInt(trimmed.substring(slash + 1).trim());
                } catch (NumberFormatException ex) {
                    return null;
                }
                if (prefix < 0 || prefix > maxBits) {
                    return null;
                }
            }
            return new IpMatcher(bytes, prefix);
        }

        boolean matches(InetAddress candidate) {
            byte[] candidateBytes = candidate.getAddress();
            if (candidateBytes.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;

            for (int i = 0; i < fullBytes; i++) {
                if (candidateBytes[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (candidateBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        }
    }
}
