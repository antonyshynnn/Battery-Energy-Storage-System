package ua.lpnu.bess.opt;

import ua.lpnu.bess.model.Battery;
import ua.lpnu.bess.model.BatteryParams;

/** Динамічне програмування за рівнянням Белмана (2.14) з лінійною інтерполяцією V і термінальною вартістю (2.15). */
public class DpOptimizer {
    public final Battery b; public int n = 161, nc = 8, nd = 8;
    public DpOptimizer(Battery b) { this.b = b; }

    private double interp(double[] V, double s, double s0, double ds) {
        double x = (s - s0) / ds; int i = (int) Math.floor(x);
        if (i < 0) return V[0]; if (i >= V.length - 1) return V[V.length - 1];
        return V[i] + (x - i) * (V[i + 1] - V[i]);
    }

    /** кандидати керувань у стані s на кроці з прогнозом навантаження L. */
    private double[] controls(double s, double L) {
        BatteryParams p = b.p; double[] c = new double[nc + nd + 3]; int m = 0;
        c[m++] = 0;
        double pc = b.pChMax(s);
        for (int k = 1; k <= nc; k++) c[m++] = pc * k / nc;
        double pd = Math.min(L, p.pDisMaxW);
        for (int j = 1; j <= nd; j++) c[m++] = -pd * j / nd;
        // «дозарядка до межі»
        if (b.next(s, pc, b.dtHolder) > p.socMax) c[m++] = b.fit(s, pc, p.socMax, true, b.dtHolder);
        if (pd > 0 && b.next(s, -pd, b.dtHolder) < p.socMin) c[m++] = b.fit(s, -pd, p.socMin, false, b.dtHolder);
        double[] r = new double[m]; System.arraycopy(c, 0, r, 0, m); return r;
    }

    private double stepCost(double s, double s2, double u, double c, double L, double dt, double sRes) {
        double pg = L + (u > 0 ? u : 0) + (u < 0 ? u : 0) + b.p.p0W; // u<0 вже від'ємне
        if (pg < 0) pg = 0;
        return c * pg * dt / 1000.0 + b.cycCost(s, s2, u) + b.calCost(s2, dt) + b.resCost(s2, sRes);
    }

    /**
     * @param price ціна, грн/кВт·год на кожен крок; load — прогноз навантаження, Вт; sRes — розклад резерву (може бути null)
     */
    public Plan solve(double s0, double[] price, double[] load, double dtH, double[] sRes, double lambdaT, double sRef) {
        long t0 = System.nanoTime();
        int H = price.length; BatteryParams p = b.p; b.dtHolder = dtH;
        double lo = p.socMin, ds = (p.socMax - p.socMin) / (n - 1);
        double[][] V = new double[H + 1][n];
        for (int i = 0; i < n; i++) V[H][i] = -lambdaT * p.etaDis0 * p.eKwh() * ((lo + i * ds) - sRef);
        for (int t = H - 1; t >= 0; t--) {
            double r = sRes == null ? 0 : sRes[t];
            for (int i = 0; i < n; i++) {
                double s = lo + i * ds, best = Double.MAX_VALUE;
                for (double u : controls(s, load[t])) {
                    double s2 = b.next(s, u, dtH);
                    if (s2 < p.socMin - 1e-9 || s2 > p.socMax + 1e-9) continue;
                    s2 = Math.max(p.socMin, Math.min(p.socMax, s2));
                    double v = stepCost(s, s2, u, price[t], load[t], dtH, r) + interp(V[t + 1], s2, lo, ds);
                    if (v < best) best = v;
                }
                V[t][i] = best;
            }
        }
        Plan pl = new Plan(); pl.u = new double[H]; pl.soc = new double[H + 1]; pl.V = V; pl.cost = 0;
        pl.grid = new double[n]; for (int i = 0; i < n; i++) pl.grid[i] = lo + i * ds;
        double s = s0; pl.soc[0] = s;
        for (int t = 0; t < H; t++) {
            double r = sRes == null ? 0 : sRes[t], best = Double.MAX_VALUE, bu = 0, bs = s;
            for (double u : controls(s, load[t])) {
                double s2 = b.next(s, u, dtH);
                if (s2 < p.socMin - 1e-9 || s2 > p.socMax + 1e-9) continue;
                s2 = Math.max(p.socMin, Math.min(p.socMax, s2));
                double v = stepCost(s, s2, u, price[t], load[t], dtH, r) + interp(V[t + 1], s2, lo, ds);
                if (v < best) { best = v; bu = u; bs = s2; }
            }
            if (t == 0) pl.cost = best;
            pl.u[t] = bu; s = bs; pl.soc[t + 1] = s;
        }
        pl.nanos = System.nanoTime() - t0;
        return pl;
    }
}
