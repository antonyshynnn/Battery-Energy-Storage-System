package ua.lpnu.bess.app;

import java.io.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Експерименти розділу 4: порівняння стратегій, чутливість до вартості акумулятора, демонстрація виходу за вікно 20–80 %. */
public class Experiments {
    static final int DAYS = 90, WARM = 14;
    static List<Controller> controllers(BatteryParams p) {
        Battery full = new Battery(p), naive = new Battery(p, false, false);
        return List.of(new Controllers.NoBattery(), new Controllers.Threshold(full),
            new Controllers.RollingDp("ДП без зносу та з лінійним ККД (аналог LP/MPC)", naive),
            new Controllers.RollingDp("Запропонований метод (ДП; повна модель)", full), new Controllers.Oracle(full));
    }
    static void table(PrintWriter w, String tag, Env e, BatteryParams p) {
        int spd = e.stepsPerDay(), from = WARM * spd, to = e.n(); Battery truth = new Battery(p);
        Result base = null;
        for (Controller c : controllers(p)) {
            Result r = Simulator.run(e, truth, c, 0.5, from, to, false, null); if (base == null) base = r;
            w.printf(Locale.US, "%s,%s,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.3f%n", tag, c.name(), r.energyCost, r.cycCost, r.calCost, r.net(), base.net() - r.net(), r.efc(p.eKwh()), (to - from) * e.dtH / 24.0, r.maxSolveMs);
        }
    }
    public static void main(String[] a) throws Exception {
        new File("out/results").mkdirs();
        Env e = Synthetic.make(DAYS, 1.0, 42, 0.12, 1.0, 1.0, 0.20);
        // E1: базові сценарії
        try (PrintWriter w = new PrintWriter("out/results/e1_strategies.csv")) {
            w.println("scenario,strategy,energy_cost,cyc_cost,cal_cost,net_cost,saving_vs_nobat,efc,days,max_solve_ms");
            BatteryParams pa = new BatteryParams(); pa.cBat = 0.72 * 108 * 42; table(w, "A_pack", e, pa);
            BatteryParams pb = new BatteryParams(); pb.cBat = 25000; table(w, "B_device", e, pb);
            BatteryParams pc = new BatteryParams(); pc.cBat = 25000; pc.nRef = 2000; table(w, "C_device_longlife", e, pc);
        }
        // E2: чутливість до вартості заміни
        try (PrintWriter w = new PrintWriter("out/results/e2_sensitivity.csv")) {
            w.println("c_bat,kappa0,strategy,net_cost,saving_vs_nobat,efc");
            for (double cb : new double[]{500, 1000, 1500, 2000, 3000, 4000, 6000, 8000, 12000, 16000, 25000}) {
                BatteryParams p = new BatteryParams(); p.cBat = cb; Battery truth = new Battery(p); int spd = e.stepsPerDay();
                Result base = null;
                for (Controller c : controllers(p)) {
                    Result r = Simulator.run(e, truth, c, 0.5, WARM * spd, e.n(), false, null); if (base == null) base = r;
                    w.printf(Locale.US, "%.0f,%.3f,%s,%.2f,%.2f,%.2f%n", cb, p.kappa0(), c.name(), r.net(), base.net() - r.net(), r.efc(p.eKwh()));
                }
            }
        }
        // E3: траєкторії на «дефіцитній» добі
        try (PrintWriter w = new PrintWriter("out/results/e3_day.csv")) {
            int spd = e.stepsPerDay(); int day = -1; double mx = 0;
            for (int d = WARM; d < DAYS; d++) { double m = 0; for (int s = 0; s < spd; s++) m = Math.max(m, e.price[d * spd + s]); if (m > mx) { mx = m; day = d; } }
            BatteryParams p = new BatteryParams(); p.cBat = 1000; Battery truth = new Battery(p);
            w.println("day," + day + ",peak_price," + mx);
            w.println("hour,price,load,soc_threshold,soc_dp,u_dp,soc_naive");
            Result rt = Simulator.run(e, truth, new Controllers.Threshold(truth), 0.5, day * spd, (day + 1) * spd, true, null);
            Controller dpc = new Controllers.RollingDp("dp", truth);
            Result rd = Simulator.run(e, truth, dpc, 0.5, day * spd, (day + 1) * spd, true, null);
            Result rn = Simulator.run(e, truth, new Controllers.RollingDp("naive", new Battery(p, false, false)), 0.5, day * spd, (day + 1) * spd, true, null);
            for (int s = 0; s < spd; s++) w.printf(Locale.US, "%d,%.3f,%.1f,%.4f,%.4f,%.1f,%.4f%n", s, e.price[day * spd + s], e.load[day * spd + s], rt.socTrace[s + 1], rd.socTrace[s + 1], rd.uTrace[s], rn.socTrace[s + 1]);
            // функція цінності для візуалізації
            Battery bm = new Battery(p); DpOptimizer dp = new DpOptimizer(bm); double[] pr = Arrays.copyOfRange(e.price, day * spd, (day + 1) * spd), ld = Arrays.copyOfRange(e.load, day * spd, (day + 1) * spd);
            Plan pl = dp.solve(0.5, pr, ld, 1.0, null, Arrays.stream(pr).average().orElse(0), 0.5);
            try (PrintWriter v = new PrintWriter("out/results/e3_value.csv")) {
                v.println("t,soc,V"); for (int t = 0; t < spd; t++) for (int i = 0; i < pl.grid.length; i += 4) v.printf(Locale.US, "%d,%.4f,%.4f%n", t, pl.grid[i], pl.V[t][i]);
            }
        }
        // E4: карта доцільності: беззбиткова вартість заміни залежно від «дефіцитності» цін
        try (PrintWriter w = new PrintWriter("out/results/e4_breakeven.csv")) {
            w.println("scarcity_prob,peak_factor_note,mean_peak_price,mean_night_price,breakeven_cbat,breakeven_kappa0,saving_at_cbat_1000");
            for (double sp : new double[]{0.0, 0.12, 0.3, 0.6, 1.0}) {
                Env e2 = Synthetic.make(45, 1.0, 42, sp, 1.0, 1.0, 0.20); int spd = e2.stepsPerDay();
                double pk = 0, nt = 0; int cp = 0, cn = 0;
                for (int k = WARM * spd; k < e2.n(); k++) { double h = e2.hourOfDay(k); if (h >= 17 && h < 23) { pk += e2.price[k]; cp++; } if (h < 6) { nt += e2.price[k]; cn++; } }
                double lo = 100, hi = 40000; double sav1000 = 0;
                for (int it = 0; it < 11; it++) {
                    double mid = (lo + hi) / 2; BatteryParams p = new BatteryParams(); p.cBat = mid; Battery truth = new Battery(p);
                    Result r0 = Simulator.run(e2, truth, new Controllers.NoBattery(), 0.5, WARM * spd, e2.n(), false, null);
                    Result r = Simulator.run(e2, truth, new Controllers.RollingDp("dp", truth), 0.5, WARM * spd, e2.n(), false, null);
                    if (r0.net() - r.net() > 0.5) lo = mid; else hi = mid;
                }
                { BatteryParams p = new BatteryParams(); p.cBat = 1000; Battery truth = new Battery(p);
                  Result r0 = Simulator.run(e2, truth, new Controllers.NoBattery(), 0.5, WARM * spd, e2.n(), false, null);
                  Result r = Simulator.run(e2, truth, new Controllers.RollingDp("dp", truth), 0.5, WARM * spd, e2.n(), false, null); sav1000 = r0.net() - r.net(); }
                BatteryParams pk2 = new BatteryParams(); pk2.cBat = lo;
                w.printf(Locale.US, "%.2f,-,%.2f,%.2f,%.0f,%.3f,%.2f%n", sp, pk / cp, nt / cn, lo, pk2.kappa0(), sav1000);
            }
        }
        System.out.println("done");
    }
}
