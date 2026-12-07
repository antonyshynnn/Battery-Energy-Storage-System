package ua.lpnu.bess.device;

import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Підпис запитів EcoFlow Open Platform: параметри сортуються за ключем, додаються accessKey, nonce, timestamp; HMAC-SHA256 (hex). */
public class HmacSigner {
    final String accessKey, secretKey;
    public HmacSigner(String accessKey, String secretKey) { this.accessKey = accessKey; this.secretKey = secretKey; }

    /** розгортає вкладені структури: a.b=1, arr[0]=x */
    @SuppressWarnings("unchecked")
    static void flatten(String prefix, Object v, Map<String, String> out) {
        if (v instanceof Map<?, ?> m) for (var e : ((Map<String, Object>) m).entrySet()) flatten(prefix.isEmpty() ? e.getKey() : prefix + "." + e.getKey(), e.getValue(), out);
        else if (v instanceof List<?> l) for (int i = 0; i < l.size(); i++) flatten(prefix + "[" + i + "]", l.get(i), out);
        else out.put(prefix, String.valueOf(v));
    }
    public String signString(Map<String, Object> params, String nonce, String timestamp) {
        TreeMap<String, String> flat = new TreeMap<>(); flatten("", params == null ? Map.of() : params, flat);
        StringBuilder sb = new StringBuilder();
        for (var e : flat.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append('&');
        sb.append("accessKey=").append(accessKey).append("&nonce=").append(nonce).append("&timestamp=").append(timestamp);
        return sb.toString();
    }
    public String sign(Map<String, Object> params, String nonce, String timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] h = mac.doFinal(signString(params, nonce, timestamp).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); for (byte x : h) sb.append(String.format("%02x", x)); return sb.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public Map<String, String> headers(Map<String, Object> params) {
        String nonce = String.valueOf(100000 + new Random().nextInt(900000)), ts = String.valueOf(System.currentTimeMillis());
        Map<String, String> h = new LinkedHashMap<>(); h.put("accessKey", accessKey); h.put("nonce", nonce); h.put("timestamp", ts); h.put("sign", sign(params, nonce, ts)); return h;
    }
}
