package ua.lpnu.bess.app;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Е11: експерименти на реальних погодинних цінах РДН (вересень–листопад 2026, дані Оператора ринку). */
public class Experiments4 {
    public static void main(String[] a) throws Exception {
        new File("out/results").mkdirs();
        Env e1 = CsvIO.readEnv(Path.of("data/oree/prices.csv"), Path.of("data/oree/load.csv"), 1.0);
        try (PrintWriter w = new PrintWriter("out/results/e11_real.csv")) {
            w.println("scenario;kappa0;strategy;net_cost;saving_vs_nobat;efc");
            Object[][] sc = {{"River Pro, ціна пристрою", 25000.0, 800.0, 0}, {"River Pro, вартість пакета", 3266.0, 800.0, 0}, {"Стаціонарна LFP, κ0=3,3", 100000.0, 6000.0, 1}, {"Стаціонарна LFP, κ0=2,0", 60000.0, 6000.0, 1}, {"Стаціонарна LFP, κ0=1,0", 30000.0, 6000.0, 1}};
            for (Object[] s : sc) {
                boolean st = (int) s[3] == 1; BatteryParams p = st ? Experiments2.stationary((double) s[1]) : new BatteryParams(); p.cBat = (double) s[1]; p.nRef = (double) s[2];
                Env e = st ? Experiments2.scale(e1, 5) : e1; double b = Experiments2.base(e, p);
                Battery full = new Battery(p), naive = new Battery(p, false, false);
                List<Controller> cs = List.of(new Controllers.Threshold(full), new Controllers.RollingDp("ДП без зносу (аналог LP/MPC)", naive), new Controllers.RollingDp("Запропонований метод", full), new Controllers.Oracle(full));
                for (Controller c : cs) { double[] ef = new double[3]; double n = Experiments2.net(e, p, c, ef); w.printf(Locale.US, "%s;%.2f;%s;%.2f;%.2f;%.2f%n", s[0], p.kappa0(), c.name(), n, b - n, ef[0]); }
            }
        }
        // розгортка за вартістю зносу для стаціонарної системи
        try (PrintWriter w = new PrintWriter("out/results/e11_sweep.csv")) {
            w.println("cbat;kappa0;saving;efc;oracle");
            Env e = Experiments2.scale(e1, 5);
            for (double cb : new double[]{6000, 12000, 20000, 30000, 45000, 60000, 80000, 100000, 130000}) {
                BatteryParams p = Experiments2.stationary(cb); Battery full = new Battery(p); double b = Experiments2.base(e, p);
                double[] ef = new double[3];
                double n = Experiments2.net(e, p, new Controllers.RollingDp("ДП", full), ef), no = Experiments2.net(e, p, new Controllers.Oracle(full), null);
                w.printf(Locale.US, "%.0f;%.3f;%.2f;%.2f;%.2f%n", cb, p.kappa0(), b - n, ef[0], b - no);
            }
        }
        // чутливість до надбавки розподілу (dist) для κ0=1,0 і 2,0
        try (PrintWriter w = new PrintWriter("out/results/e11_dist.csv")) {
            w.println("dist;kappa0;saving;efc");
            double[] mk = new double[e1.n()]; String[] ls = Files.readAllLines(Path.of("data/oree/mkt.csv")).toArray(new String[0]); int k = 0;
            for (int i = 1; i < ls.length; i++) { String[] t = ls[i].split(","); for (int h = 1; h <= 24; h++) mk[k++] = Double.parseDouble(t[h]) / 1000; }
            for (double dist : new double[]{0.0, 0.5, 1.0, 2.0, 3.0}) for (double cb : new double[]{30000, 60000}) {
                double[] pr = new double[mk.length]; for (int i = 0; i < pr.length; i++) pr[i] = (mk[i] + dist) * 1.2;
                Env e = Experiments2.scale(new Env(1.0, pr, e1.load), 5); BatteryParams p = Experiments2.stationary(cb); Battery full = new Battery(p); double b = Experiments2.base(e, p); double[] ef = new double[3];
                double n = Experiments2.net(e, p, new Controllers.RollingDp("ДП", full), ef);
                w.printf(Locale.US, "%.1f;%.3f;%.2f;%.2f%n", dist, p.kappa0(), b - n, ef[0]);
            }
        }
    }
    /** Розгортка за вартістю заміни для RIVER Pro на реальних цінах. */
    public static class RpSweep {
        public static void main(String[] a) throws Exception {
            Env e = CsvIO.readEnv(Path.of("data/oree/prices.csv"), Path.of("data/oree/load.csv"), 1.0);
            try (PrintWriter w = new PrintWriter("out/results/e11_rp.csv")) {
                w.println("cbat;kappa0;saving;efc");
                for (double cb : new double[]{500, 1000, 1500, 2000, 3266}) {
                    BatteryParams p = new BatteryParams(); p.cBat = cb; Battery full = new Battery(p); double[] ef = new double[3];
                    double n = Experiments2.net(e, p, new Controllers.RollingDp("ДП", full), ef), b = Experiments2.base(e, p);
                    w.printf(Locale.US, "%.0f;%.3f;%.2f;%.2f%n", cb, p.kappa0(), b - n, ef[0]);
                }
            }
        }
    }
}
