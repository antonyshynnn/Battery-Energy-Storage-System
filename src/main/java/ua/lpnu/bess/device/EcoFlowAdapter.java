package ua.lpnu.bess.device;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.*;

/**
 * Адаптер хмарного API EcoFlow (REST Quota). Назви показників і шаблони команд для конкретної моделі задаються
 * конфігурацією, оскільки moduleType/operateType/params залежать від виробу і для RIVER Pro мають бути підтверджені
 * відповіддю пристрою (розділ 4). Живу інтеграцію цим кодом не перевірено: перевірено лише формування підпису та запитів на локальному mock-сервері.
 */
public class EcoFlowAdapter implements DeviceAdapter {
    public static class Config {
        public String baseUrl = "https://api-e.ecoflow.com"; public String accessKey, secretKey, serial;
        public String socKey = "soc", loadKey = "load", inKey = "inW", outKey = "outW"; // ключі у відповіді quota/all
        public String cmdCharge = "{\"sn\":\"${sn}\",\"params\":{\"chargePower\":${power}}}";
        public String cmdDischarge = "{\"sn\":\"${sn}\",\"params\":{\"acOutput\":1}}";
        public String cmdIdle = "{\"sn\":\"${sn}\",\"params\":{\"chargePower\":0}}";
        public Capabilities caps = new Capabilities(720, 660, 600, true);
    }
    final Config cfg; final HmacSigner signer; final HttpClient http;
    public EcoFlowAdapter(Config cfg) { this(cfg, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()); }
    public EcoFlowAdapter(Config cfg, HttpClient http) { this.cfg = cfg; this.http = http; this.signer = new HmacSigner(cfg.accessKey, cfg.secretKey); }
    public Capabilities capabilities() { return cfg.caps; }

    public State readState() throws IOException {
        Map<String, Object> q = new LinkedHashMap<>(); q.put("sn", cfg.serial);
        String body = send("GET", "/iot-open/sign/device/quota/all?sn=" + cfg.serial, q, null);
        double soc = num(body, cfg.socKey) / 100.0;
        return new State(soc, num(body, cfg.inKey), num(body, cfg.outKey), num(body, cfg.loadKey), System.currentTimeMillis());
    }
    public void apply(Command c) throws IOException {
        String t = switch (c.mode()) { case CHARGE -> cfg.cmdCharge; case DISCHARGE -> cfg.cmdDischarge; default -> cfg.cmdIdle; };
        String json = t.replace("${sn}", cfg.serial).replace("${power}", String.valueOf(Math.round(c.powerW())));
        send("PUT", "/iot-open/sign/device/quota", jsonToParams(json), json);
    }

    /** спрощений розбір плоского JSON команди для підпису (рівні вкладеності розгортаються HmacSigner) */
    static Map<String, Object> jsonToParams(String json) {
        Map<String, Object> m = new LinkedHashMap<>(); Map<String, Object> params = new LinkedHashMap<>();
        Matcher sn = Pattern.compile("\"sn\"\\s*:\\s*\"([^\"]+)\"").matcher(json); if (sn.find()) m.put("sn", sn.group(1));
        Matcher p = Pattern.compile("\"params\"\\s*:\\s*\\{([^}]*)\\}").matcher(json);
        if (p.find()) for (String kv : p.group(1).split(",")) { String[] a = kv.split(":", 2); if (a.length == 2) params.put(a[0].replace("\"", "").trim(), a[1].replace("\"", "").trim()); }
        if (!params.isEmpty()) m.put("params", params); return m;
    }
    static double num(String json, String key) throws IOException {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9.]+)").matcher(json);
        if (!m.find()) throw new IOException("у відповіді немає показника " + key); return Double.parseDouble(m.group(1));
    }
    String send(String method, String path, Map<String, Object> signParams, String json) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(cfg.baseUrl + path)).timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json;charset=UTF-8");
        signer.headers(signParams).forEach(b::header);
        b = method.equals("GET") ? b.GET() : b.method(method, HttpRequest.BodyPublishers.ofString(json));
        try {
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode());
            Matcher code = Pattern.compile("\"code\"\\s*:\\s*\"?(\\d+)\"?").matcher(r.body());
            if (code.find() && !code.group(1).equals("0")) throw new IOException("код API " + code.group(1) + " (напр. 1006 – команди заблоковано для моделі)");
            return r.body();
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
    }
}
