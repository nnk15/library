package com.library.security;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the real client IP safely behind the Next.js Thin Proxy.
 * Only trusts X-Library-Client-IP when X-Library-Proxy-Auth carries a valid HMAC-SHA256 signature
 * computed with PROXY_SHARED_SECRET; otherwise falls back to request.getRemoteAddr().
 */
@Component
public class ClientIpResolver {

    public static final String HEADER_CLIENT_IP = "X-Library-Client-IP";
    public static final String HEADER_PROXY_AUTH = "X-Library-Proxy-Auth";

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Pattern VALID_IP_CHARS = Pattern.compile("^[0-9a-fA-F:.]{3,45}$");

    private final byte[] proxySecretBytes;

    public ClientIpResolver(
        @Value("${app.security.proxy-shared-secret:}") String proxySharedSecret
    ) {
        String trimmed = proxySharedSecret == null ? "" : proxySharedSecret.trim();
        this.proxySecretBytes = trimmed.isEmpty() ? null : trimmed.getBytes(StandardCharsets.UTF_8);
    }

    public String resolve(HttpServletRequest request) {
        if (proxySecretBytes != null) {
            String rawIp = request.getHeader(HEADER_CLIENT_IP);
            String providedSig = request.getHeader(HEADER_PROXY_AUTH);
            String normalizedIp = normalizeIp(rawIp);
            if (normalizedIp != null && providedSig != null && !providedSig.isBlank()) {
                if (verifySignature(normalizedIp, providedSig.trim())) {
                    return normalizedIp;
                }
            }
        }
        String remote = normalizeIp(request.getRemoteAddr());
        return remote != null ? remote : "unknown";
    }

    public String signForTesting(String rawIp) {
        String normalized = normalizeIp(rawIp);
        if (normalized == null || proxySecretBytes == null) {
            throw new IllegalStateException("Cannot sign invalid IP or empty proxy secret");
        }
        return HexFormat.of().formatHex(computeHmac(normalized));
    }

    private boolean verifySignature(String normalizedIp, String providedHex) {
        byte[] providedBytes;
        try {
            providedBytes = HexFormat.of().parseHex(providedHex);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        byte[] expectedBytes = computeHmac(normalizedIp);
        return MessageDigest.isEqual(expectedBytes, providedBytes);
    }

    private byte[] computeHmac(String normalizedIp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(proxySecretBytes, HMAC_ALGORITHM));
            return mac.doFinal(normalizedIp.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute proxy client IP HMAC", ex);
        }
    }

    public static String normalizeIp(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String candidate = raw.trim().toLowerCase(Locale.ROOT);
        if (candidate.startsWith("::ffff:")) {
            candidate = candidate.substring("::ffff:".length());
        }
        if (!VALID_IP_CHARS.matcher(candidate).matches()) {
            return null;
        }
        return candidate;
    }
}
