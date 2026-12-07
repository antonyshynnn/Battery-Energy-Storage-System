package ua.lpnu.bess.opt;

import java.util.Arrays;
import ua.lpnu.bess.model.Battery;
import ua.lpnu.bess.sim.Env;

/** Реалізації стратегій: без батареї, порогова, ДП на ковзному горизонті (повна/спрощена модель), оракул. */
public class Controllers {
    public static class NoBattery implements Controller {
        public String name() { return "Без накопичувача"; }
        public double decide(Env e, int k, double soc) { return 0; }
    }

    /** Порогова: заряд у найдешевші 25 % годин наступних 24 год, розряд у найдорожчі 25 %; межі 20–80 %. */
    public static class Threshold implements Controller {
        final Battery b; final Forecaster f = new Forecaster();
        public Threshold(Battery b) { this.b = b; }
        public String name() { return "Порогова (rule-based)"; }
        public double decide(Env e, int k, double soc) {
            int to = Math.min(e.n(), k + e.stepsPerDay()); double[] pr = f.priceFor(e, k, k, to);
            double[] s = pr.clone(); Arrays.sort(s); double q25 = s[(int) (0.25 * (s.length - 1))], q75 = s[(int) (0.75 * (s.length - 1))];
            double c = e.price[k];
            if (c <= q25 && soc < b.p.sHi) return b.p.pChMaxW;
            if (c >= q75 && soc > b.p.sLo) return -Math.min(e.load[k], b.p.pDisMaxW);
            return 0;
        }
    }

    /** ДП на ковзному горизонті. model – модель, яку «знає» оптимізатор (може бути спрощеною). */
    public static class RollingDp implements Controller {
        public final DpOptimizer dp; final Forecaster f = new Forecaster(); final String nm; double ms; public double[] sRes; public double[] sResAbs;
        public int maxH = 48;
        public RollingDp(String name, Battery model) { this.nm = name; this.dp = new DpOptimizer(model); }
        public String name() { return nm; }
        public double lastSolveMs() { return ms; }
        public double decide(Env e, int k, double soc) {
            int spd = e.stepsPerDay(); int to = Math.min(e.n(), Math.max(e.knownEnd(k), k + spd)); to = Math.min(to, k + maxH * (int) (1 / e.dtH));
            if (to <= k) to = Math.min(e.n(), k + 1);
            double[] pr = f.priceFor(e, k, k, to), ld = f.loadFor(e, k, k, to);
            ld[0] = e.load[k]; // поточне навантаження виміряне
            double lam = Arrays.stream(pr).average().orElse(0);
            double[] sr = null; if (sResAbs != null) { sr = new double[to - k]; for (int t = k; t < to; t++) sr[t - k] = sResAbs[t]; } else if (sRes != null) { sr = new double[to - k]; for (int t = k; t < to; t++) sr[t - k] = sRes[t % spd]; }
            Plan p = dp.solve(soc, pr, ld, e.dtH, sr, lam, soc); ms = p.nanos / 1e6; return p.u[0];
        }
    }

    /** Лише резерв: тримає накопичувач повністю зарядженим незалежно від цін. */
    public static class AlwaysFull implements Controller {
        final Battery b; public AlwaysFull(Battery b) { this.b = b; }
        public String name() { return "Завжди повний заряд (лише резерв)"; }
        public double decide(Env e, int k, double soc) { return soc < b.p.socMax - 0.01 ? b.pChMax(soc) : 0; }
    }

    /** Оракул: ДП із точним знанням цін і навантаження на кожну добу (верхня оцінка). */
    public static class Oracle implements Controller {
        final DpOptimizer dp; Plan plan; int base = -1;
        public Oracle(Battery model) { dp = new DpOptimizer(model); }
        public String name() { return "Оракул (ідеальний прогноз)"; }
        public double decide(Env e, int k, double soc) {
            int spd = e.stepsPerDay();
            if (plan == null || k - base >= plan.u.length) {
                base = k; int to = Math.min(e.n(), k + spd);
                double[] pr = Arrays.copyOfRange(e.price, k, to), ld = Arrays.copyOfRange(e.load, k, to);
                plan = dp.solve(soc, pr, ld, e.dtH, null, Arrays.stream(pr).average().orElse(0), soc);
            }
            return plan.u[k - base];
        }
    }
}
