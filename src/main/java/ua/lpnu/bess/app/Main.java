package ua.lpnu.bess.app;

import java.nio.file.*;
import java.util.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.device.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.sim.*;

/** Точка входу: experiments | demo. Для живого запуску див. LiveRunner та README. */
public class Main {
    public static void main(String[] a) throws Exception {
        String mode = a.length > 0 ? a[0] : "demo";
        if (mode.equals("experiments")) { Experiments.main(a); return; }
        if (mode.equals("gen")) { Env g = Synthetic.make(Integer.parseInt(a[2]), 1.0, 42, 0.3, 1.0, 1.0, 0.20); Files.createDirectories(Path.of(a[1]));
            StringBuilder sp = new StringBuilder("t,price\n"), sl = new StringBuilder("t,load\n");
            for (int k = 0; k < g.n(); k++) { sp.append(k).append(',').append(String.format(Locale.US, "%.3f", g.price[k])).append('\n'); sl.append(k).append(',').append(String.format(Locale.US, "%.1f", g.load[k])).append('\n'); }
            Files.writeString(Path.of(a[1], "prices.csv"), sp.toString()); Files.writeString(Path.of(a[1], "load.csv"), sl.toString()); return; }
        if (mode.equals("backtest")) { backtest(a); return; }
        // demo: 3 доби в прискореному режимі з імітованим пристроєм
        Env e = Synthetic.make(21, 1.0, 7, 0.3, 1.0, 1.0, 0.20);
        BatteryParams p = new BatteryParams(); p.cBat = 1000; Battery model = new Battery(p);
        SimulatedDevice dev = new SimulatedDevice(new Battery(p), 0.5, 1.0);
        LiveRunner run = new LiveRunner(dev, model, e, 14 * 24);
        for (int i = 0; i < 24; i++) { dev.setLoad(e.load[run.k]); run.tick(); }
        run.log.forEach(System.out::println);
    }

    /** java Main backtest prices.csv load.csv out_dir [cBat] [nRef] [dtH] – ретроспективне порівняння стратегій на даних користувача. */
    static void backtest(String[] a) throws Exception {
        if (a.length < 4) { System.err.println("Використання: backtest prices.csv load.csv out_dir [cBat=25000] [nRef=800] [dtH=1]"); System.exit(2); }
        BatteryParams p = new BatteryParams(); if (a.length > 4) p.cBat = Double.parseDouble(a[4]); if (a.length > 5) p.nRef = Double.parseDouble(a[5]);
        double dt = a.length > 6 ? Double.parseDouble(a[6]) : 1.0;
        Env e = CsvIO.readEnv(Path.of(a[1]), Path.of(a[2]), dt); Path out = Path.of(a[3]); Files.createDirectories(out);
        int from = Math.min(e.n() - 1, 7 * e.stepsPerDay()); Battery truth = new Battery(p); List<Result> rs = new ArrayList<>();
        for (Controller c : Experiments.controllers(p)) rs.add(Simulator.run(e, truth, c, 0.5, from, e.n(), false, null));
        CsvIO.writeResultsCsv(out.resolve("results.csv"), rs, p.eKwh()); CsvIO.writeResultsJson(out.resolve("results.json"), rs, p.eKwh());
        for (Result r : rs) System.out.printf(Locale.US, "%-52s net=%9.2f грн  (енергія %.2f, знос %.2f)%n", r.name, r.net(), r.energyCost, r.cycCost + r.calCost);
    }
}
