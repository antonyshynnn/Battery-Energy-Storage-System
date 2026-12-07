package ua.lpnu.bess.app;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import ua.lpnu.bess.device.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/**
 * Веб-панель системи оптимального керування накопичувачем (шар подання, розділ 3).
 * Лише стандартна бібліотека JDK: HttpServer + статична сторінка. Запуск: java -cp ... ua.lpnu.bess.app.WebServer [порт]
 * Маршрути: /api/config, /api/plan, /api/econ, /api/live/reset, /api/live/tick, /api/live/state.
 */
public class WebServer {
    static final LocalDate START = LocalDate.of(2026, 1, 1);
    static final int WARM = YearExperiments.WARM;
    static final Map<String, Env> ENVS = new ConcurrentHashMap<>();
    static final Map<String, String> ECON = new ConcurrentHashMap<>();
    static final double[] NO_RES = null;

    // ---------- допоміжне ----------
    static Map<String, String> q(HttpExchange x) {
        Map<String, String> m = new HashMap<>(); String s = x.getRequestURI().getRawQuery(); if (s == null) return m;
        for (String kv : s.split("&")) { int i = kv.indexOf('='); if (i > 0) m.put(kv.substring(0, i), URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8)); }
        return m;
    }
    static double d(Map<String, String> m, String k, double def) { try { return Double.parseDouble(m.get(k)); } catch (Exception e) { return def; } }
    static int i(Map<String, String> m, String k, int def) { try { return Integer.parseInt(m.get(k)); } catch (Exception e) { return def; } }
    static Env env(int house, boolean rp) throws IOException {
        String key = house + (rp ? "r" : "s"); Env e = ENVS.get(key); if (e == null) { e = YearExperiments.house(house, rp); ENVS.put(key, e); } return e;
    }
    static BatteryParams params(Map<String, String> m) {
        boolean st = !"rp".equals(m.get("device"));
        BatteryParams p = st ? Experiments2.stationary(d(m, "cbat", 60000)) : new BatteryParams();
        p.cBat = d(m, "cbat", st ? 60000 : 3266); p.nRef = d(m, "nref", st ? 6000 : 800); p.wRes = d(m, "wres", 0);
        if (m.containsKey("socmin")) p.socMin = d(m, "socmin", p.socMin);
        return p;
    }
    static Controller ctl(String s, BatteryParams p) {
        Battery full = new Battery(p), naive = new Battery(p, false, false);
        return switch (s == null ? "prop" : s) {
            case "thr" -> new Controllers.Threshold(full);
            case "naive" -> new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive);
            case "oracle" -> new Controllers.Oracle(full);
            case "none" -> new Controllers.NoBattery();
            default -> new Controllers.RollingDp("Запропонований метод", full);
        };
    }
    static String arr(double[] a, int from, int to, int dec) {
        StringBuilder b = new StringBuilder("["); String f = "%." + dec + "f";
        for (int k = from; k < to; k++) { if (k > from) b.append(','); b.append(String.format(Locale.US, f, a[k])); } return b.append(']').toString();
    }
    static String esc(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    static void send(HttpExchange x, int code, String type, byte[] body) throws IOException {
        x.getResponseHeaders().set("Content-Type", type + "; charset=utf-8"); x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(code, body.length); try (OutputStream o = x.getResponseBody()) { o.write(body); }
    }
    interface H { String h(Map<String, String> m) throws Exception; }
    static void api(HttpServer s, String path, H h) {
        s.createContext(path, x -> { try { send(x, 200, "application/json", h.h(q(x)).getBytes(StandardCharsets.UTF_8)); }
            catch (Exception e) { send(x, 500, "application/json", ("{\"error\":" + esc(String.valueOf(e)) + "}").getBytes(StandardCharsets.UTF_8)); } });
    }

    // ---------- API ----------
    static String config(Map<String, String> m) throws IOException {
        Env e = env(1, false); int days = e.n() / 24;
        return "{\"days\":" + days + ",\"warm\":" + WARM + ",\"start\":\"" + START + "\",\"houses\":[1,2,3,4,6,7,8,9,10]," +
            "\"stat\":{\"eKwh\":5.0,\"pW\":2500,\"cBat\":60000,\"nRef\":6000},\"rp\":{\"eKwh\":0.72,\"pW\":660,\"cBat\":3266,\"nRef\":800}}";
    }

    static String plan(Map<String, String> m) throws Exception {
        BatteryParams p = params(m); int house = i(m, "house", 1); boolean st = !"rp".equals(m.get("device")); Env e = env(house, !st);
        int day = Math.max(WARM, Math.min(e.n() / 24 - 1, i(m, "day", 120))); int from = day * 24, to = from + 24; double soc0 = d(m, "soc0", 0.5);
        String strat = m.getOrDefault("strategy", "prop"); Controller c = ctl(strat, p);
        Result r = Simulator.run(e, new Battery(p), c, soc0, from, to, true, null);
        Result b = Simulator.run(e, new Battery(p), new Controllers.NoBattery(), soc0, from, to, true, null);
        double[] u = r.uTrace, soc = r.socTrace; double[] grid = new double[24], price = new double[24], load = new double[24];
        double chg = 0, dis = 0;
        for (int h = 0; h < 24; h++) { price[h] = e.price[from + h]; load[h] = e.load[from + h]; grid[h] = Math.max(0, load[h] + u[h] + p.p0W); if (u[h] > 0) chg += u[h] / 1000; else dis -= u[h] / 1000; }
        return "{\"date\":\"" + START.plusDays(day) + "\",\"day\":" + day + ",\"strategy\":" + esc(r.name) + ",\"kappa0\":" + String.format(Locale.US, "%.3f", p.kappa0()) +
            ",\"price\":" + arr(price, 0, 24, 3) + ",\"load\":" + arr(load, 0, 24, 0) + ",\"soc\":" + arr(soc, 0, 25, 4) + ",\"u\":" + arr(u, 0, 24, 0) + ",\"grid\":" + arr(grid, 0, 24, 0) +
            ",\"costNoBat\":" + String.format(Locale.US, "%.2f", b.net()) + ",\"costNet\":" + String.format(Locale.US, "%.2f", r.net()) + ",\"energy\":" + String.format(Locale.US, "%.2f", r.energyCost) +
            ",\"wear\":" + String.format(Locale.US, "%.2f", r.cycCost + r.calCost) + ",\"saving\":" + String.format(Locale.US, "%.2f", b.net() - r.net()) +
            ",\"chargedKwh\":" + String.format(Locale.US, "%.2f", chg) + ",\"dischargedKwh\":" + String.format(Locale.US, "%.2f", dis) + ",\"solveMs\":" + String.format(Locale.US, "%.2f", r.maxSolveMs) + "}";
    }

    static String econ(Map<String, String> m) throws Exception {
        BatteryParams p = params(m); int house = i(m, "house", 1); boolean st = !"rp".equals(m.get("device"));
        String key = (st ? "s" : "r") + house + "|" + p.cBat + "|" + p.nRef + "|" + p.socMin; String hit = ECON.get(key); if (hit != null) return hit;
        Env e = env(house, !st); Result b = YearExperiments.run(e, p, new Controllers.NoBattery());
        String[] ids = {"thr", "naive", "prop", "oracle"}; StringBuilder sb = new StringBuilder("{\"kappa0\":" + String.format(Locale.US, "%.3f", p.kappa0()) + ",\"days\":" + (e.n() / 24 - WARM) + ",\"baseline\":" + String.format(Locale.US, "%.2f", b.net()) + ",\"rows\":[");
        double fac = 365.0 / (e.n() / 24 - WARM); double propAnnual = 0;
        for (int j = 0; j < ids.length; j++) {
            Controller c = ctl(ids[j], p); Result r = YearExperiments.run(e, p, c); double sav = b.net() - r.net(); double ann = sav * fac; if (ids[j].equals("prop")) propAnnual = ann;
            if (j > 0) sb.append(',');
            sb.append("{\"id\":\"").append(ids[j]).append("\",\"name\":").append(esc(r.name)).append(",\"saving\":").append(String.format(Locale.US, "%.2f", sav)).append(",\"annual\":").append(String.format(Locale.US, "%.2f", ann))
              .append(",\"wear\":").append(String.format(Locale.US, "%.2f", r.cycCost + r.calCost)).append(",\"efc\":").append(String.format(Locale.US, "%.1f", r.efc(p.eKwh()))).append("}");
        }
        double rate = d(m, "rate", 0.15), npv = -p.cBat; for (int t = 1; t <= 10; t++) npv += propAnnual / Math.pow(1 + rate, t);
        double pay = propAnnual > 0 ? p.cBat / propAnnual : -1;
        // умова життєздатності циклу (2.16): різниця цін на кВт·год має перевищувати κ0 з урахуванням ККД
        double eta = p.etaCh0 * p.etaDis0;
        sb.append("],\"npv\":").append(String.format(Locale.US, "%.0f", npv)).append(",\"payback\":").append(String.format(Locale.US, "%.1f", pay)).append(",\"rate\":").append(rate).append(",\"eta\":").append(String.format(Locale.US, "%.3f", eta)).append("}");
        String out = sb.toString(); ECON.put(key, out); return out;
    }

    // ---------- живий режим з імітованим пристроєм ----------
    static class Live {
        Env env; Battery model; SimulatedDevice dev; LiveRunner run; int start; BatteryParams p;
        final List<double[]> hist = new ArrayList<>(); final List<String> cmds = new ArrayList<>();
    }
    static Live live;
    static synchronized String liveReset(Map<String, String> m) throws Exception {
        Live L = new Live(); L.p = params(m); boolean st = !"rp".equals(m.get("device")); L.env = env(i(m, "house", 1), !st);
        int day = Math.max(WARM, Math.min(L.env.n() / 24 - 2, i(m, "day", 120))); L.start = day * 24;
        L.model = new Battery(L.p); L.dev = new SimulatedDevice(new Battery(L.p), 0.5, 1.0); L.run = new LiveRunner(L.dev, L.model, L.env, L.start); live = L; return liveState();
    }
    static synchronized String liveTick(Map<String, String> m) throws Exception {
        if (live == null) liveReset(m); int n = Math.max(1, Math.min(48, i(m, "n", 1)));
        for (int s = 0; s < n && live.run.k < live.env.n() - 1; s++) {
            int k = live.run.k; live.dev.setLoad(live.env.load[k]); double soc0 = live.dev.soc; long t0 = System.nanoTime(); live.run.tick();
            double u = live.dev.readState().chargeW() - live.dev.readState().dischargeW();
            live.hist.add(new double[]{k, live.env.price[k], soc0, u, live.env.load[k], (System.nanoTime() - t0) / 1e6});
            DeviceAdapter.Command c = DeviceAdapter.Command.fromSetpoint(u);
            live.cmds.add(String.format(Locale.US, "%s %02d:00  ціна %.2f грн/кВт·год  SoC %.0f %%  →  %s %.0f Вт", START.plusDays(k / 24), k % 24, live.env.price[k], soc0 * 100, switch (c.mode()) { case CHARGE -> "ЗАРЯД"; case DISCHARGE -> "РОЗРЯД"; default -> "ОЧІКУВАННЯ"; }, c.powerW()));
        }
        return liveState();
    }
    static synchronized String liveState() {
        if (live == null) return "{\"ready\":false}";
        StringBuilder sb = new StringBuilder("{\"ready\":true,\"safe\":" + live.run.isSafe() + ",\"soc\":" + String.format(Locale.US, "%.4f", live.dev.soc) + ",\"k\":" + live.run.k + ",\"start\":" + live.start +
            ",\"eNomWh\":" + live.p.eNomWh + ",\"pMaxW\":" + live.p.pChMaxW + ",\"applied\":" + live.dev.applied + ",\"hist\":[");
        for (int j = 0; j < live.hist.size(); j++) { double[] h = live.hist.get(j); if (j > 0) sb.append(','); sb.append(String.format(Locale.US, "[%.0f,%.3f,%.4f,%.0f,%.0f,%.2f]", h[0], h[1], h[2], h[3], h[4], h[5])); }
        sb.append("],\"cmds\":["); int from = Math.max(0, live.cmds.size() - 12);
        for (int j = from; j < live.cmds.size(); j++) { if (j > from) sb.append(','); sb.append(esc(live.cmds.get(j))); }
        return sb.append("]}").toString();
    }

    public static void main(String[] a) throws Exception {
        int port = a.length > 0 ? Integer.parseInt(a[0]) : 8080;
        HttpServer s = HttpServer.create(new InetSocketAddress(port), 0); s.setExecutor(Executors.newFixedThreadPool(4));
        api(s, "/api/config", WebServer::config); api(s, "/api/plan", WebServer::plan); api(s, "/api/econ", WebServer::econ);
        api(s, "/api/live/reset", WebServer::liveReset); api(s, "/api/live/tick", WebServer::liveTick); api(s, "/api/live/state", m -> liveState());
        s.createContext("/", x -> {
            try (InputStream in = WebServer.class.getResourceAsStream("/web/index.html")) {
                byte[] b = in != null ? in.readAllBytes() : Files.readAllBytes(Path.of("src/main/resources/web/index.html")); send(x, 200, "text/html", b);
            }
        });
        s.start(); System.out.println("Веб-панель: http://localhost:" + port + "/");
    }
}
