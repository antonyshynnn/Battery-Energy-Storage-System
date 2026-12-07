package ua.lpnu.bess.app;

import java.io.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Додаткові експерименти розділу 4: сценарії акумуляторів, абляція, помилка моделі, дискретизація, різні випадкові зерна. */
public class Experiments2 {
    public static final int DAYS = 90, WARM = 14;
    public static Env scale(Env e, double f) { double[] l = e.load.clone(); for (int i = 0; i < l.length; i++) l[i] *= f; return new Env(e.dtH, e.price, l); }
    public static BatteryParams stationary(double cBat) {
        BatteryParams p = new BatteryParams(); p.eNomWh = 5000; p.pChMaxW = 2500; p.pDisMaxW = 2500; p.cBat = cBat; p.nRef = 6000; p.p0W = 15; p.socMin = 0.10; return p;
    }
    public static double net(Env e, BatteryParams truthP, Controller c, double[] eff) {
        Battery truth = new Battery(truthP); int spd = e.stepsPerDay(); Result r = Simulator.run(e, truth, c, 0.5, WARM * spd, e.n(), false, null); if (eff != null) { eff[0] = r.efc(truthP.eKwh()); eff[1] = r.maxSolveMs; eff[2] = r.avgSolveMs; } return r.net();
    }
    public static double base(Env e, BatteryParams p) { return net(e, p, new Controllers.NoBattery(), null); }

    public static void main(String[] a) throws Exception {
        new File("out/results").mkdirs();
        Env e0 = Synthetic.make(DAYS, 1.0, 42, 0.12, 1.0, 1.0, 0.20), e1 = Synthetic.make(DAYS, 1.0, 42, 0.30, 1.0, 1.0, 0.20);
        // E5: сценарії акумуляторів
        try (PrintWriter w = new PrintWriter("out/results/e5_scenarios.csv")) {
            w.println("scenario,kappa0,strategy,net_cost,saving_vs_nobat,efc");
            Object[][] sc = {{"River Pro, ціна пристрою", 25000.0, 800.0, 0}, {"River Pro, вартість пакета", 3266.0, 800.0, 0}, {"Стаціонарна LFP 5 кВт·год, κ0=3,3", 100000.0, 6000.0, 1}, {"Стаціонарна LFP 5 кВт·год, κ0=2,0", 60000.0, 6000.0, 1}, {"Стаціонарна LFP 5 кВт·год, κ0=1,0", 30000.0, 6000.0, 1}};
            for (Object[] s : sc) {
                boolean st = (int) s[3] == 1; BatteryParams p = st ? stationary((double) s[1]) : new BatteryParams(); p.cBat = (double) s[1]; p.nRef = (double) s[2];
                Env e = st ? scale(e1, 5) : e1; double b = base(e, p);
                Battery full = new Battery(p), naive = new Battery(p, false, false);
                List<Controller> cs = List.of(new Controllers.Threshold(full), new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive), new Controllers.RollingDp("Запропонований метод", full), new Controllers.Oracle(full));
                for (Controller c : cs) { double[] ef = new double[3]; double n = net(e, p, c, ef); w.printf(Locale.US, "%s,%.2f,%s,%.2f,%.2f,%.2f%n", s[0], p.kappa0(), c.name(), n, b - n, ef[0]); }
            }
        }
        // E6: абляція складових моделі
        try (PrintWriter w = new PrintWriter("out/results/e6_ablation.csv")) {
            w.println("scenario,variant,net_cost,saving_vs_nobat,efc");
            for (int sc = 0; sc < 2; sc++) {
                BatteryParams p = sc == 0 ? new BatteryParams() : stationary(60000); if (sc == 0) p.cBat = 1000; Env e = sc == 0 ? e1 : scale(e1, 5); double b = base(e, p);
                String nm = sc == 0 ? "Портативний, κ0=1,7" : "Стаціонарний, κ0=2,0";
                BatteryParams noZ = p.copy(); noZ.aLo = 0; noZ.aHi = 0; BatteryParams noCal = p.copy(); noCal.alphaH = 0;
                Object[][] v = {{"Повна модель", new Battery(p)}, {"Без зон зносу (g = 1)", new Battery(noZ)}, {"Без календарної складової", new Battery(noCal)}, {"Лінійний ККД, знос є", new Battery(p, false, true)}, {"Нелінійний ККД, без зносу", new Battery(p, true, false)}, {"Лінійний ККД, без зносу", new Battery(p, false, false)}};
                for (Object[] x : v) { double[] ef = new double[3]; double n = net(e, p, new Controllers.RollingDp((String) x[0], (Battery) x[1]), ef); w.printf(Locale.US, "%s,%s,%.2f,%.2f,%.2f%n", nm, x[0], n, b - n, ef[0]); }
            }
        }
        // E7: помилка моделі (істинний ККД нижчий і більше власне споживання)
        try (PrintWriter w = new PrintWriter("out/results/e7_mismatch.csv")) {
            w.println("eta_error,p0_factor,saving_vs_nobat,efc");
            BatteryParams nom = stationary(60000); Env e = scale(e1, 5);
            for (double[] m : new double[][]{{0, 1}, {0.02, 1}, {0.05, 1}, {0.05, 2}, {0.08, 3}}) {
                BatteryParams tr = nom.copy(); tr.etaCh0 -= m[0]; tr.etaDis0 -= m[0]; tr.p0W *= m[1];
                Controller c = new Controllers.RollingDp("модель", new Battery(nom)); double[] ef = new double[3]; double n = net(e, tr, c, ef); double b = base(e, tr);
                w.printf(Locale.US, "%.2f,%.1f,%.2f,%.2f%n", m[0], m[1], b - n, ef[0]);
            }
        }
        // E8: дискретизація (вузли сітки, рівні потужності) та час розв'язання
        try (PrintWriter w = new PrintWriter("out/results/e8_grid.csv")) {
            w.println("nodes,levels,saving_vs_nobat,max_solve_ms,avg_solve_ms");
            BatteryParams p = stationary(60000); Env e = scale(e1, 5); double b = base(e, p);
            for (int[] g : new int[][]{{41, 3}, {81, 4}, {81, 8}, {161, 8}, {321, 8}, {321, 16}}) {
                Controllers.RollingDp c = new Controllers.RollingDp("dp", new Battery(p)); c.dp.n = g[0]; c.dp.nc = g[1]; c.dp.nd = g[1];
                double[] ef = new double[3]; double n = net(e, p, c, ef); w.printf(Locale.US, "%d,%d,%.2f,%.2f,%.3f%n", g[0], g[1], b - n, ef[1], ef[2]);
            }
        }
        // E9: різні випадкові зерна (генератор цін і навантаження)
        try (PrintWriter w = new PrintWriter("out/results/e9_seeds.csv")) {
            w.println("seed,strategy,saving_vs_nobat");
            BatteryParams p = stationary(60000); 
            for (long seed = 1; seed <= 6; seed++) {
                Env e = scale(Synthetic.make(DAYS, 1.0, seed, 0.2, 1.0, 1.0, 0.20), 5); double b = base(e, p); Battery full = new Battery(p), naive = new Battery(p, false, false);
                for (Controller c : List.of(new Controllers.Threshold(full), new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive), new Controllers.RollingDp("Запропонований метод", full), new Controllers.Oracle(full)))
                    w.printf(Locale.US, "%d,%s,%.2f%n", seed, c.name(), b - net(e, p, c, null));
            }
        }
        System.out.println("done2");
    }
}
