package ua.lpnu.bess.app;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Е12: накопичувач за наявності відключень мережі (додаткова цінність резерву) на реальних цінах РДН. */
public class Experiments5 {
    static final int WARM = 14;
    /** відключення: у кожну добу з імовірністю pDay – одне вікно тривалістю len год із випадковим початком. */
    public static boolean[] outages(int n, int spd, double pDay, int len, long seed, int warm) {
        boolean[] o = new boolean[n]; Random rnd = new Random(seed);
        for (int d = warm; d < n / spd; d++) if (rnd.nextDouble() < pDay) { int st = rnd.nextInt(spd - len + 1); for (int i = 0; i < len; i++) o[d * spd + st + i] = true; }
        return o;
    }
    /** розклад резерву: перед вікном відключення (за 2 год до початку) потрібен рівень, що покриває його тривалість. */
    public static double[] reserve(Env e, boolean[] o, BatteryParams p) {
        double[] s = new double[e.n()]; Forecaster f = new Forecaster();
        for (int k = 0; k < e.n(); k++) if (o[k] && (k == 0 || !o[k - 1])) {
            double need = p.socMin; int j = k; while (j < e.n() && o[j]) { need += e.load[j] * e.dtH / (p.etaDis0 * p.eNomWh); j++; }
            need = Math.min(1.0, need);
            for (int t = Math.max(0, k - 2); t < k; t++) s[t] = Math.max(s[t], need);
        }
        return s;
    }
    public static void main(String[] a) throws Exception {
        new File("out/results").mkdirs();
        Env e1 = CsvIO.readEnv(Path.of("data/oree/prices.csv"), Path.of("data/oree/load.csv"), 1.0);
        int spd = e1.stepsPerDay(), from = WARM * spd, to = e1.n();
        boolean[] out = outages(e1.n(), spd, 0.6, 4, 7, WARM);
        try (PrintWriter w = new PrintWriter("out/results/e12_outage.csv")) {
            w.println("scenario;variant;wres;saving;served_kwh;unserved_kwh;outage_kwh;efc");
            Object[][] sc = {{"River Pro, вартість пакета", 3266.0, 0}, {"Стаціонарна LFP, κ0=2,0", 60000.0, 1}};
            for (Object[] s : sc) {
                boolean st = (int) s[2] == 1; BatteryParams p = st ? Experiments2.stationary((double) s[1]) : new BatteryParams(); p.cBat = (double) s[1];
                Env e = st ? Experiments2.scale(e1, 5) : e1; Battery truth = new Battery(p);
                Result base = Simulator.runOutage(e, truth, new Controllers.NoBattery(), 0.5, from, to, out);
                List<Object[]> vs = new ArrayList<>();
                vs.add(new Object[]{"Без накопичувача", null, 0.0});
                vs.add(new Object[]{"Порогова (rule-based)", new Controllers.Threshold(new Battery(p)), 0.0});
                vs.add(new Object[]{"Завжди повний заряд", new Controllers.AlwaysFull(new Battery(p)), 0.0});
                for (double wr : new double[]{0, 1, 3, 10, 30}) {
                    BatteryParams pm = p.copy(); pm.wRes = wr; Controllers.RollingDp c = new Controllers.RollingDp("Метод, відомий графік", new Battery(pm));
                    if (wr > 0) c.sResAbs = reserve(e, out, pm); vs.add(new Object[]{wr == 0 ? "Метод без урахування відключень" : "Метод із відомим графіком", c, wr});
                }
                BatteryParams pb = p.copy(); pb.wRes = 10; Controllers.RollingDp cb = new Controllers.RollingDp("Метод, сталий резерв 50 %", new Battery(pb));
                double[] blind = new double[e.n()]; Arrays.fill(blind, 0.5); cb.sResAbs = blind; vs.add(new Object[]{"Метод зі сталим резервом 50 %", cb, 10.0});
                for (Object[] v : vs) {
                    Controller c = v[1] == null ? new Controllers.NoBattery() : (Controller) v[1];
                    Result r = Simulator.runOutage(e, new Battery(p), c, 0.5, from, to, out);
                    w.printf(Locale.US, "%s;%s;%.0f;%.2f;%.2f;%.2f;%.2f;%.2f%n", s[0], v[0], (double) v[2], base.net() - r.net(), r.servedKwh, r.unservedKwh, r.outageLoadKwh, r.efc(p.eKwh()));
                }
            }
        }
    }
}
