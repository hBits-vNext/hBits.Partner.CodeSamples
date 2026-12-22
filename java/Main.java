// hBits partner API: request signing. See README.md for the scheme.
// Java 11 or later. Run with: java java/Main.java
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class Main {
    private static final SecureRandom RANDOM = new SecureRandom();

    static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    static String sha256Hex(String data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return toHex(digest.digest(data.getBytes(StandardCharsets.UTF_8)));
    }

    static String buildStringToSign(String method, String path, String timestamp, String nonce,
                                    String domain, String body) throws Exception {
        return String.join("\n", method.toUpperCase(Locale.ROOT), path, timestamp, nonce, domain, sha256Hex(body));
    }

    static String generateSignature(String secret, String stringToSign) throws Exception {
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = hmac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(digest);
    }

    static String generateNonce() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return toHex(bytes);
    }

    // Returns the headers for one request. Make new headers for every request.
    // path: from /api/ on, with no query string. body: the exact string you send ("" for a GET).
    static Map<String, String> signPartnerRequest(String partnerId, String secret, String domain,
                                                  String method, String path, String body) throws Exception {
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        String nonce = generateNonce();
        String stringToSign = buildStringToSign(method, path, timestamp, nonce, domain, body);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-partner-id", partnerId);
        headers.put("x-domain", domain);
        headers.put("x-timestamp", timestamp);
        headers.put("x-nonce", nonce);
        headers.put("x-signature", generateSignature(secret, stringToSign));
        return headers;
    }

    // Sends one signed request. body: the JSON string for a POST, or "" for a GET.
    // Serialize the body once. The signature covers these exact bytes.
    // Returns the HTTP status.
    static int callPartnerApi(String baseUrl, String partnerId, String secret, String domain,
                              String method, String path, String query, String body) throws Exception {
        Map<String, String> headers = signPartnerRequest(partnerId, secret, domain, method, path, body);
        HttpRequest.BodyPublisher publisher = body.isEmpty()
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path + query))
                .method(method, publisher);
        for (Map.Entry<String, String> header : headers.entrySet()) {
            builder.header(header.getKey(), header.getValue());
        }
        if (!body.isEmpty()) {
            builder.header("Content-Type", "application/json");
        }
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return response.statusCode();
    }

    static boolean checkTestVector() throws Exception {
        String body = "{\"firstname\":\"Test\",\"lastname\":\"User\",\"emailAddress\":\"test.user@example.com\","
                + "\"mobileCountryCode\":\"+91\",\"mobileNumber\":\"0000000000\",\"country\":\"India\"}";
        String stringToSign = buildStringToSign(
                "POST",
                "/api/partner/add/customer",
                "1767225600",
                "000102030405060708090a0b0c0d0e0f",
                "https://partner.example.com",
                body);
        String signature = generateSignature("test-secret-not-a-real-key", stringToSign);
        boolean ok = MessageDigest.isEqual(
                signature.getBytes(StandardCharsets.UTF_8),
                "DquRK6nnlVULGcw9UyxAYnO0x+mA+Zh2g9j2yAnM61I=".getBytes(StandardCharsets.UTF_8));
        System.out.println("Test vector: " + (ok ? "OK" : "FAILED"));
        return ok;
    }

    public static void main(String[] args) throws Exception {
        if (!checkTestVector()) {
            System.exit(1);
        }

        String baseUrl = System.getenv("HBITS_API_BASE_URL");
        String partnerId = System.getenv("HBITS_PARTNER_ID");
        String secret = System.getenv("HBITS_PARTNER_SECRET");
        String domain = System.getenv("HBITS_PARTNER_DOMAIN");
        if (baseUrl == null || partnerId == null || secret == null || domain == null) {
            System.out.println("Set HBITS_API_BASE_URL, HBITS_PARTNER_ID, HBITS_PARTNER_SECRET and "
                    + "HBITS_PARTNER_DOMAIN to send a request.");
            return;
        }

        // A POST looks the same, for example:
        // callPartnerApi(baseUrl, partnerId, secret, domain, "POST", "/api/partner/add/customer", "", customerJson);
        int status = callPartnerApi(baseUrl, partnerId, secret, domain,
                "GET", "/api/partners/properties", "?skip=0&take=1", "");
        System.out.println("GET /api/partners/properties status: " + status);
    }
}
