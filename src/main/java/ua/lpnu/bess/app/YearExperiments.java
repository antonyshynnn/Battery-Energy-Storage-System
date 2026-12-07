package ua.lpnu.bess.app;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Експерименти на реальних даних: ціни РДН (01.01–24.11.2026) і погодинні профілі будинків REFIT (2014). Запуск: YearExperiments <частина>. */
public class YearExperiments {
    static final int WARM = 14; static final double RP_SCALE = 0.4, RP_CAP = 600;
    static Env house(int n, boolean rp) throws IOException {
        Env e = CsvIO.readEnv(Path.of("data/oree_year/prices.csv"), Path.of("data/oree_year/load_house_" + n + ".csv"), 1.0);
        double[] l = e.load.clone(); if (rp) for (int i = 0; i < l.length; i++) l[i] = Math.min(RP_CAP, l[i] * RP_SCALE);
        return new Env(1.0, e.price, l);
    }
    static BatteryParams params(boolean st, double cBat, double nRef) { BatteryParams p = st ? Experiments2.stationary(cBat) : new BatteryParams(); p.cBat = cBat; p.nRef = nRef; return p; }
    static Result run(Env e, BatteryParams p, Controller c) { return Simulator.run(e, new Battery(p), c, 0.5, WARM * e.stepsPerDay(), e.n(), false, null); }
    static double base(Env e, BatteryParams p) { return run(e, p, new Controllers.NoBattery()).net(); }
    static PrintWriter pw(String f, String head) throws IOException { new File("out/results").mkdirs(); PrintWriter w = new PrintWriter("out/results/" + f); w.println(head); w.flush(); return w; }
    static final Object[][] SC = {{"River Pro, ціна пристрою", 25000.0, 800.0, 0}, {"River Pro, вартість пакета", 3266.0, 800.0, 0}, {"Стаціонарна LFP, κ0=3,3", 100000.0, 6000.0, 1}, {"Стаціонарна LFP, κ0=2,0", 60000.0, 6000.0, 1}, {"Стаціонарна LFP, κ0=1,0", 30000.0, 6000.0, 1}};
    static int[] monthOfStep(int from, int n) { int[] md = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30}; int[] m = new int[n - from]; for (int k = from; k < n; k++) { int d = k / 24, mo = 0; while (d >= md[mo]) { d -= md[mo]; mo++; } m[k - from] = mo; } return m; }

    public static void main(String[] a) throws Exception {
        String part = a[0];
        if (part.equals("scen")) {
            try (PrintWriter w = pw("y1_scenarios.csv", "scenario;kappa0;strategy;energy;wear;net;saving;efc"); PrintWriter wm = pw("y1_monthly.csv", "scenario;month;saving_proposed;saving_threshold;nobat_cost")) {
                for (Object[] s : SC) {
                    boolean st = (int) s[3] == 1; BatteryParams p = params(st, (double) s[1], (double) s[2]); Env e = house(1, !st);
                    Result b = run(e, p, new Controllers.NoBattery()); Battery full = new Battery(p), naive = new Battery(p, false, false);
                    Result rp = null, rt = null;
                    for (Controller c : List.of(new Controllers.Threshold(full), new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive), new Controllers.RollingDp("Запропонований метод", full), new Controllers.Oracle(full))) {
                        Result r = run(e, p, c); if (c.name().startsWith("Запроп")) rp = r; if (c.name().startsWith("Порогова")) rt = r;
                        w.printf(Locale.US, "%s;%.2f;%s;%.2f;%.2f;%.2f;%.2f;%.2f%n", s[0], p.kappa0(), c.name(), r.energyCost, r.cycCost + r.calCost, r.net(), b.net() - r.net(), r.efc(p.eKwh())); w.flush();
                    }
                    int[] mo = monthOfStep(WARM * 24, e.n()); double[] sp = new double[11], stt = new double[11], nb = new double[11];
                    for (int i = 0; i < mo.length; i++) { double d1 = rp.stepNet[i] - (i > 0 ? rp.stepNet[i - 1] : 0), d2 = rt.stepNet[i] - (i > 0 ? rt.stepNet[i - 1] : 0), d0 = b.stepNet[i] - (i > 0 ? b.stepNet[i - 1] : 0); sp[mo[i]] += d0 - d1; stt[mo[i]] += d0 - d2; nb[mo[i]] += d0; }
                    for (int m = 0; m < 11; m++) wm.printf(Locale.US, "%s;%d;%.2f;%.2f;%.2f%n", s[0], m + 1, sp[m], stt[m], nb[m]); wm.flush();
                }
            }
        } else if (part.equals("sweep")) {
            try (PrintWriter w = pw("y2_sweep.csv", "device;cbat;kappa0;saving;gross_saving;wear;efc;oracle")) {
                for (int rp = 0; rp < 2; rp++) for (double cb : rp == 1 ? new double[]{500, 1000, 1500, 2000, 3266} : new double[]{6000, 12000, 20000, 30000, 45000, 60000, 80000, 100000, 130000}) {
                    boolean st = rp == 0; BatteryParams p = params(st, cb, st ? 6000 : 800); Env e = house(1, !st); Result b = run(e, p, new Controllers.NoBattery());
                    Result r = run(e, p, new Controllers.RollingDp("ДП", new Battery(p))); double or = st ? b.net() - run(e, p, new Controllers.Oracle(new Battery(p))).net() : Double.NaN;
                    w.printf(Locale.US, "%s;%.0f;%.3f;%.2f;%.2f;%.2f;%.2f;%.2f%n", st ? "stat" : "rp", cb, p.kappa0(), b.net() - r.net(), b.energyCost - r.energyCost, r.cycCost + r.calCost, r.efc(p.eKwh()), or); w.flush();
                }
            }
        } else if (part.equals("houses")) {
            try (PrintWriter w = pw("y3_houses.csv", "house;mean_w;kappa0;strategy;saving")) {
                for (int h : new int[]{1, 2, 3, 4, 6, 7, 8, 9, 10}) for (double cb : new double[]{30000, 60000}) {
                    BatteryParams p = params(true, cb, 6000); Env e = house(h, false); double b = base(e, p); Battery full = new Battery(p), naive = new Battery(p, false, false); double mean = Arrays.stream(e.load).average().orElse(0);
                    for (Controller c : List.of(new Controllers.Threshold(full), new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive), new Controllers.RollingDp("Запропонований метод", full)))
                        { w.printf(Locale.US, "%d;%.0f;%.2f;%s;%.2f%n", h, mean, p.kappa0(), c.name(), b - run(e, p, c).net()); w.flush(); }
                }
            }
        } else if (part.equals("abl")) {
            try (PrintWriter w = pw("y4_ablation.csv", "scenario;variant;saving;efc"); PrintWriter wm = pw("y4_mismatch.csv", "eta_error;p0_factor;saving;efc"); PrintWriter wg = pw("y4_grid.csv", "nodes;levels;saving;max_ms;avg_ms")) {
                for (int sc = 0; sc < 2; sc++) {
                    BatteryParams p = sc == 0 ? params(false, 1000, 800) : params(true, 60000, 6000); Env e = house(1, sc == 0); double b = base(e, p); String nm = sc == 0 ? "RIVER Pro, κ0=1,7" : "Стаціонарна, κ0=2,0";
                    BatteryParams noZ = p.copy(); noZ.aLo = 0; noZ.aHi = 0; BatteryParams noCal = p.copy(); noCal.alphaH = 0;
                    Object[][] v = {{"Повна модель", new Battery(p)}, {"Без зон зносу (g = 1)", new Battery(noZ)}, {"Без календарної складової", new Battery(noCal)}, {"Лінійний ККД, знос є", new Battery(p, false, true)}, {"Нелінійний ККД, без зносу", new Battery(p, true, false)}, {"Лінійний ККД, без зносу", new Battery(p, false, false)}};
                    for (Object[] x : v) { Result r = run(e, p, new Controllers.RollingDp((String) x[0], (Battery) x[1])); w.printf(Locale.US, "%s;%s;%.2f;%.2f%n", nm, x[0], b - r.net(), r.efc(p.eKwh())); w.flush(); }
                }
                BatteryParams nom = params(true, 60000, 6000); Env e = house(1, false);
                for (double[] m : new double[][]{{0, 1}, {0.02, 1}, {0.05, 1}, {0.05, 2}, {0.08, 3}}) {
                    BatteryParams tr = nom.copy(); tr.etaCh0 -= m[0]; tr.etaDis0 -= m[0]; tr.p0W *= m[1];
                    Result r = run(e, tr, new Controllers.RollingDp("модель", new Battery(nom))); wm.printf(Locale.US, "%.2f;%.1f;%.2f;%.2f%n", m[0], m[1], base(e, tr) - r.net(), r.efc(tr.eKwh())); wm.flush();
                }
                double b = base(e, nom);
                for (int[] g : new int[][]{{41, 3}, {81, 4}, {81, 8}, {161, 8}, {321, 8}, {321, 16}}) {
                    Controllers.RollingDp c = new Controllers.RollingDp("dp", new Battery(nom)); c.dp.n = g[0]; c.dp.nc = g[1]; c.dp.nd = g[1]; Result r = run(e, nom, c);
                    wg.printf(Locale.US, "%d;%d;%.2f;%.2f;%.3f%n", g[0], g[1], b - r.net(), r.maxSolveMs, r.avgSolveMs); wg.flush();
                }
            }
        } else if (part.equals("day")) {
            BatteryParams p = params(true, 60000, 6000); Env e = house(1, false); int spd = 24;
            double best = -1, bw = 1e9; int dMax = 0, dWin = 0;
            for (int d = WARM; d < e.n() / spd; d++) { double ev = 0, md = 0; for (int h = 17; h < 23; h++) ev += e.price[d * spd + h] / 6; for (int h = 10; h < 15; h++) md += e.price[d * spd + h] / 5; if (ev - md > best && d > 90) { best = ev - md; dMax = d; } }
            double bestW = -1; for (int d = WARM; d < 60; d++) { double ev = 0, md = 0; for (int h = 17; h < 23; h++) ev += e.price[d * spd + h] / 6; for (int h = 10; h < 15; h++) md += e.price[d * spd + h] / 5; double mx = 0; for (int h = 0; h < 24; h++) mx = Math.max(mx, e.price[d * spd + h]); if (mx > bestW) { bestW = mx; dWin = d; } }
            try (PrintWriter w = pw("y6_day.csv", "day;hour;price;load;soc_threshold;soc_naive;soc_proposed")) {
                for (int d : new int[]{dMax, dWin}) {
                    double[][] soc = new double[3][]; Battery full = new Battery(p), naive = new Battery(p, false, false);
                    List<Controller> cs = List.of(new Controllers.Threshold(full), new Controllers.RollingDp("naive", naive), new Controllers.RollingDp("prop", full));
                    for (int i = 0; i < 3; i++) soc[i] = Simulator.run(e, new Battery(p), cs.get(i), 0.5, d * spd, (d + 1) * spd, true, null).socTrace;
                    for (int h = 0; h < 24; h++) w.printf(Locale.US, "%d;%d;%.3f;%.1f;%.4f;%.4f;%.4f%n", d, h, e.price[d * spd + h], e.load[d * spd + h], soc[0][h + 1], soc[1][h + 1], soc[2][h + 1]);
                }
            }
        } else if (part.equals("outage")) {
            Env e1 = null; int spd = 24, from = WARM * spd; 
            try (PrintWriter w = pw("y5_outage.csv", "scenario;variant;wres;saving;served_kwh;unserved_kwh;outage_kwh;efc")) {
                Object[][] sc = {{"River Pro, вартість пакета", 3266.0, 0}, {"Стаціонарна LFP, κ0=2,0", 60000.0, 1}};
                for (Object[] s : sc) {
                    boolean st = (int) s[2] == 1; BatteryParams p = params(st, (double) s[1], st ? 6000 : 800); Env e = house(1, !st); boolean[] out = Experiments5.outages(e.n(), spd, 0.6, 4, 7, WARM);
                    Result base = Simulator.runOutage(e, new Battery(p), new Controllers.NoBattery(), 0.5, from, e.n(), out);
                    List<Object[]> vs = new ArrayList<>(); vs.add(new Object[]{"Без накопичувача", null, 0.0}); vs.add(new Object[]{"Порогова (rule-based)", new Controllers.Threshold(new Battery(p)), 0.0}); vs.add(new Object[]{"Завжди повний заряд", new Controllers.AlwaysFull(new Battery(p)), 0.0});
                    for (double wr : new double[]{0, 1, 3, 10, 30}) { BatteryParams pm = p.copy(); pm.wRes = wr; Controllers.RollingDp c = new Controllers.RollingDp("Метод", new Battery(pm)); if (wr > 0) c.sResAbs = Experiments5.reserve(e, out, pm); vs.add(new Object[]{wr == 0 ? "Метод без урахування відключень" : "Метод із відомим графіком", c, wr}); }
                    BatteryParams pb = p.copy(); pb.wRes = 10; Controllers.RollingDp cb = new Controllers.RollingDp("Метод, сталий резерв", new Battery(pb)); double[] bl = new double[e.n()]; Arrays.fill(bl, 0.5); cb.sResAbs = bl; vs.add(new Object[]{"Метод зі сталим резервом 50 %", cb, 10.0});
                    for (Object[] v : vs) { Controller c = v[1] == null ? new Controllers.NoBattery() : (Controller) v[1]; Result r = Simulator.runOutage(e, new Battery(p), c, 0.5, from, e.n(), out);
                        w.printf(Locale.US, "%s;%s;%.0f;%.2f;%.2f;%.2f;%.2f;%.2f%n", s[0], v[0], (double) v[2], base.net() - r.net(), r.servedKwh, r.unservedKwh, r.outageLoadKwh, r.efc(p.eKwh())); w.flush(); }
                }
            }
        }
        System.out.println("done " + part);
    }
}
