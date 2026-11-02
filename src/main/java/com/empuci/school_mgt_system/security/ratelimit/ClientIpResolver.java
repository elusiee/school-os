package com.empuci.school_mgt_system.security.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

public class ClientIpResolver {

    private final RateLimitProperties properties;

    public ClientIpResolver(RateLimitProperties properties) {
        this.properties = properties;
    }

    public String resolve(HttpServletRequest request) {

        String peer = normalize(request.getRemoteAddr());

        if (peer == null) {
            return "unknown";
        }

        if (!properties.getProxy().isEnabled()
                || !isTrusted(peer)) {
            return peer;
        }

        String forwarded =
                request.getHeader("X-Forwarded-For");

        if (!StringUtils.hasText(forwarded)) {
            return peer;
        }

        List<String> chain = new ArrayList<>();

        for (String part : forwarded.split(",")) {

            String ip = normalize(part.trim());

            if (ip == null) {
                // Malformed forwarding header: do not trust it.
                return peer;
            }

            chain.add(ip);
        }

        chain.add(peer);

        // Walk right to left, skipping trusted proxies.
        for (int i = chain.size() - 1; i >= 0; i--) {

            String candidate = chain.get(i);

            if (!isTrusted(candidate)) {
                return candidate;
            }
        }

        return chain.get(0);
    }

    private boolean isTrusted(String ip) {

        for (String configured :
                properties.getProxy().getTrustedProxies()) {

            if (configured == null || configured.isBlank()) {
                continue;
            }

            try {
                String range = configured.trim();

                if (!range.contains("/")) {

                    String trustedIp = normalize(range);

                    if (trustedIp != null
                            && trustedIp.equals(ip)) {
                        return true;
                    }

                    continue;
                }

                String[] parts = range.split("/", 2);

                byte[] network = InetAddress
                        .getByName(parts[0].trim())
                        .getAddress();

                byte[] address = InetAddress
                        .getByName(ip)
                        .getAddress();

                int prefix = Integer.parseInt(parts[1].trim());

                if (network.length != address.length
                        || prefix < 0
                        || prefix > network.length * 8) {
                    continue;
                }

                boolean matches = true;

                for (int bit = 0; bit < prefix; bit++) {

                    int mask = 1 << (7 - (bit % 8));

                    if ((network[bit / 8] & mask)
                            != (address[bit / 8] & mask)) {
                        matches = false;
                        break;
                    }
                }

                if (matches) {
                    return true;
                }

            } catch (Exception ignored) {
                // Invalid proxy configuration never grants trust.
            }
        }

        return false;
    }

    private String normalize(String value) {

        if (!StringUtils.hasText(value)) {
            return null;
        }

        String ip = value.trim();

        if (ip.startsWith("[") && ip.contains("]")) {
            ip = ip.substring(1, ip.indexOf(']'));
        }

        // Accept IP literals only, not hostnames.
        if (!ip.matches("[0-9a-fA-F:.%]+")) {
            return null;
        }

        try {
            return InetAddress.getByName(ip).getHostAddress();
        } catch (Exception e) {
            return null;
        }
    }
}