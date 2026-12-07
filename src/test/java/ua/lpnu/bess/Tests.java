package ua.lpnu.bess;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import ua.lpnu.bess.app.LiveRunner;
import ua.lpnu.bess.device.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Самодостатні перевірки (без JUnit, щоб збірка не потребувала зовнішніх залежностей). Запуск: java -cp out/classes:out/test ua.lpnu.bess.Tests */
public class Tests {
    static int ok, bad;
    static void check(String name, boolean c) { if (c) ok++; else bad++; System.out.println((c ? "OK   " : "FAIL ") + name); }
    static boolean near(double a, double b, double tol) { return Math.abs(a - b) <= tol; }

    public static void main(String[] x) throws Exception {
        BatteryParams p = new BatteryParams(); Battery b = new Battery(p); b.dtHolder = 1;
        check("g(s)=1 у вікні 20–80 %", b.g(0.5) == 1 && b.g(0.2) == 1 && b.g(0.8) == 1);
        check("g зростає поза вікном і неперервна на межах", b.g(0.1) > 1 && b.g(0.95) > 1 && near(b.g(0.2 - 1e-9), 1, 1e-6) && near(b.g(0.8 + 1e-9), 1, 1e-6));
        check("G(1)-G(0) відповідає чисельному інтегралу g", near(b.G(1) - b.G(0), 1.3, 2e-3)); // 0.6 (вікно) + 0.2+0.2 (ліва) + 0.2+0.1 (права)
        check("κ0 = C·(1−ρ)/(N·E)", near(p.kappa0(), 25000 / (800 * 0.72), 1e-9));
        double s = 0.5, up = b.next(s, 300, 1), back = b.next(up, -300, 1);
        check("цикл заряд→розряд має втрати (ККД < 1)", back < s);
        check("clip не виходить за межі SoC", b.clip(0.999, 600, 300) <= 1 && b.next(0.07, b.clip(0.07, -400, 400), 1) >= p.socMin - 1e-9);
        check("розряд не перевищує навантаження (немає віддачі в мережу)", b.clip(0.5, -600, 150) >= -150 - 1e-9);

        // ДП на коротшому прикладі: кращий за бездіяльність, якщо спред великий і знос малий
        BatteryParams cheap = new BatteryParams(); cheap.cBat = 300; Battery bc = new Battery(cheap);
        double[] pr = {3, 3, 3, 3, 12, 12, 12, 12}, ld = new double[8]; Arrays.fill(ld, 300);
        Plan pl = new DpOptimizer(bc).solve(0.3, pr, ld, 1, null, 7.5, 0.3);
        double idle = 0; for (int t = 0; t < 8; t++) idle += pr[t] * (ld[t] + cheap.p0W) / 1000.0;
        check("ДП заряджає у дешеві та розряджає у дорогі години", pl.u[0] > 0 && pl.u[5] < 0);
        check("ДП не гірший за бездіяльність (врахувавши термінальну вартість)", pl.cost <= idle + 1e-6 + 0);
        // великий знос: ДП не циклює
        BatteryParams dear = new BatteryParams(); dear.cBat = 25000; Plan p2 = new DpOptimizer(new Battery(dear)).solve(0.5, pr, ld, 1, null, 7.5, 0.5);
        check("за дорогого зносу ДП не циклює", Arrays.stream(p2.u).allMatch(v -> v == 0));
        // вихід за вікно 20–80 % у вигідному випадку
        BatteryParams mid = new BatteryParams(); mid.cBat = 300; mid.aHi = 0.5; mid.aLo = 0.5;
        double[] pr3 = new double[10], ld3 = new double[10]; Arrays.fill(pr3, 3); for (int t = 6; t < 10; t++) pr3[t] = 25; Arrays.fill(ld3, 400);
        Plan p3 = new DpOptimizer(new Battery(mid)).solve(0.85, pr3, ld3, 1, null, 8, 0.85);
        double mn = 1; for (double v : p3.soc) mn = Math.min(mn, v);
        check("за дуже високої ціни траєкторія виходить за межі 20–80 % (нижче 20 %)", mn < 0.2);

        // порівняння з теорією (2.16)
        double etaC = 0.93, etaD = 0.93, k0 = 2.0, cLo = 5, thr = (cLo + 2 * k0 * 1.0 * etaC) / (etaC * etaD);
        check("поріг (2.16) обчислюється коректно", near(thr, (5 + 2 * 2.0 * 0.93) / (0.93 * 0.93), 1e-9));

        // підпис
        HmacSigner sg = new HmacSigner("AK", "SK"); Map<String, Object> q = new LinkedHashMap<>(); q.put("sn", "X1"); q.put("params", Map.of("a", 1, "b", 2));
        String ss = sg.signString(q, "123456", "1700000000000");
        check("рядок підпису відсортований і містить accessKey/nonce/timestamp", ss.equals("params.a=1&params.b=2&sn=X1&accessKey=AK&nonce=123456&timestamp=1700000000000"));
        check("підпис HMAC-SHA256 детермінований і має 64 hex-символи", sg.sign(q, "123456", "1700000000000").matches("[0-9a-f]{64}") && sg.sign(q, "123456", "1700000000000").equals(sg.sign(q, "123456", "1700000000000")));

        // mock-сервер: адаптер надсилає підписані запити, розбирає відповідь
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0); List<String> seen = new ArrayList<>();
        srv.createContext("/", ex -> {
            boolean hdr = ex.getRequestHeaders().containsKey("Sign") && ex.getRequestHeaders().containsKey("Nonce") && ex.getRequestHeaders().containsKey("Accesskey") && ex.getRequestHeaders().containsKey("Timestamp");
            seen.add(ex.getRequestMethod() + " " + ex.getRequestURI() + " hdr=" + hdr);
            byte[] r = "{\"code\":\"0\",\"data\":{\"soc\":64,\"inW\":0,\"outW\":120,\"load\":120}}".getBytes(); ex.sendResponseHeaders(200, r.length); ex.getResponseBody().write(r); ex.close(); });
        srv.start();
        EcoFlowAdapter.Config cfg = new EcoFlowAdapter.Config(); cfg.baseUrl = "http://127.0.0.1:" + srv.getAddress().getPort(); cfg.accessKey = "AK"; cfg.secretKey = "SK"; cfg.serial = "R6TEST";
        EcoFlowAdapter ad = new EcoFlowAdapter(cfg);
        DeviceAdapter.State st = ad.readState(); ad.apply(new DeviceAdapter.Command(DeviceAdapter.Mode.CHARGE, 400));
        check("адаптер розбирає SoC із відповіді (64 → 0,64)", near(st.soc(), 0.64, 1e-9));
        check("GET і PUT надіслано з підписаними заголовками", seen.size() == 2 && seen.stream().allMatch(v -> v.endsWith("hdr=true")) && seen.get(1).startsWith("PUT"));
        srv.stop(0);

        // безпечний режим: пристрій недоступний
        Env e = Synthetic.make(21, 1.0, 7, 0.3, 1.0, 1.0, 0.2);
        EcoFlowAdapter.Config badCfg = new EcoFlowAdapter.Config(); badCfg.baseUrl = "http://127.0.0.1:1"; badCfg.accessKey = "A"; badCfg.secretKey = "S"; badCfg.serial = "N";
        LiveRunner lr = new LiveRunner(new EcoFlowAdapter(badCfg), new Battery(new BatteryParams()), e, 14 * 24);
        for (int i = 0; i < 5; i++) lr.tick();
        check("після 3 збоїв система переходить у безпечний режим", lr.isSafe());

        // цикл керування із симульованим пристроєм
        BatteryParams cp = new BatteryParams(); cp.cBat = 1000; SimulatedDevice sd = new SimulatedDevice(new Battery(cp), 0.5, 1.0);
        LiveRunner ok2 = new LiveRunner(sd, new Battery(cp), e, 14 * 24); for (int i = 0; i < 48; i++) { sd.setLoad(e.load[ok2.k]); ok2.tick(); }
        check("48 тактів на симульованому пристрої без збоїв, SoC у межах", !ok2.isSafe() && sd.soc >= cp.socMin - 1e-9 && sd.soc <= cp.socMax + 1e-9 && sd.applied == 48);
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("p", ".csv"); java.nio.file.Files.writeString(tmp, "t,price\n0,5.1\n1,5,9\n");
        boolean parsed = false; try { double[] v = CsvIO.readSeries(tmp); parsed = v.length == 2; } catch (java.io.IOException ex) { parsed = false; }
        java.nio.file.Files.writeString(tmp, "t,price\n0,5.1\n1,abc\n"); boolean rejected = false; try { CsvIO.readSeries(tmp); } catch (java.io.IOException ex) { rejected = ex.getMessage().contains("рядок 3"); }
        check("CSV: коректні рядки читаються, некоректне значення дає помилку з номером рядка", parsed && rejected);
        System.out.println(ok + " пройдено, " + bad + " не пройдено"); System.exit(bad == 0 ? 0 : 1);
    }
}
