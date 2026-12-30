package forge.tbld.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * Seat tokens (the site's {@code docs/game-server-api.md}, "Seat tokens"): a JWT signed with HS256 and the
 * shared secret, naming the user, the match and the seat. The site issues them; the game server checks them.
 */
public final class TbldSeatToken {
    private TbldSeatToken() {
    }

    /**
     * What a valid token says. {@code watch}: a spectator's token (the site's watch link), which names the match but no seat; a
     * spectator sees only what every player sees and can do nothing in the game.
     */
    public record Claims(String userId, String matchId, int seat, String name, boolean watch) {
        public Claims(final String userId, final String matchId, final int seat, final String name) {
            this(userId, matchId, seat, name, false);
        }
    }

    /** The claims of a token with a valid signature whose {@code exp} is after {@code nowMillis}, or null. */
    public static Claims verify(final String token, final String secret, final long nowMillis) {
        if (token == null || secret == null || secret.isEmpty()) {
            return null;
        }
        final String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            return null;
        }
        try {
            final Base64.Decoder b64 = Base64.getUrlDecoder();
            if (!MessageDigest.isEqual(hmac(secret, parts[0] + "." + parts[1]), b64.decode(parts[2]))) {
                return null;
            }
            final JsonObject header = JsonParser.parseString(new String(b64.decode(parts[0]), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!header.has("alg") || !"HS256".equals(header.get("alg").getAsString())) {
                return null;
            }
            final JsonObject p = JsonParser.parseString(new String(b64.decode(parts[1]), StandardCharsets.UTF_8)).getAsJsonObject();
            if (p.get("exp").getAsLong() * 1000 <= nowMillis) {
                return null;
            }
            final boolean watch = p.has("watch") && p.get("watch").getAsBoolean();
            return new Claims(p.get("sub").getAsString(), p.get("match").getAsString(), watch ? 0 : p.get("seat").getAsInt(),
                    p.has("name") ? p.get("name").getAsString() : "", watch);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    /** A token as the site makes it (for tests). */
    public static String sign(final Claims c, final long iatSeconds, final long expSeconds, final String secret) {
        final Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        final JsonObject header = new JsonObject();
        header.addProperty("alg", "HS256");
        header.addProperty("typ", "JWT");
        final JsonObject p = new JsonObject();
        p.addProperty("sub", c.userId());
        p.addProperty("match", c.matchId());
        if (c.watch()) {
            p.addProperty("watch", true);
        } else {
            p.addProperty("seat", c.seat());
        }
        p.addProperty("name", c.name());
        p.addProperty("iat", iatSeconds);
        p.addProperty("exp", expSeconds);
        final String body = b64.encodeToString(header.toString().getBytes(StandardCharsets.UTF_8)) + "."
                + b64.encodeToString(p.toString().getBytes(StandardCharsets.UTF_8));
        return body + "." + b64.encodeToString(hmac(secret, body));
    }

    /** Whether an {@code Authorization} header is {@code Bearer <secret>}, compared in constant time. */
    public static boolean isBearer(final String header, final String secret) {
        if (header == null || secret == null || secret.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(header.getBytes(StandardCharsets.UTF_8),
                ("Bearer " + secret).getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hmac(final String secret, final String data) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
