package ua.lpnu.bess.model;

/** Модель накопичувача: ККД (2.4), межі потужності (2.5), вартість зносу (2.10–2.12). */
public class Battery {
    public final BatteryParams p;
    private final double[] Gtab; private static final int NG = 2000;
    /** Прапорці спрощених моделей для базлайнів (лінійна модель без зносу). */
    public final boolean nonlinear, wear;

    public Battery(BatteryParams p) { this(p, true, true); }
    public Battery(BatteryParams p, boolean nonlinear, boolean wear) {
        this.p = p; this.nonlinear = nonlinear; this.wear = wear;
        Gtab = new double[NG + 1];
        for (int i = 1; i <= NG; i++) {
            double s0 = (i - 1) / (double) NG, s1 = i / (double) NG;
            Gtab[i] = Gtab[i - 1] + 0.5 * (g(s0) + g(s1)) / NG;
        }
    }
    /** щільність зносу g(s) (2.10) */
    public double g(double s) {
        if (s < p.sLo) return 1 + p.aLo * Math.pow((p.sLo - s) / p.sLo, p.m);
        if (s > p.sHi) return 1 + p.aHi * Math.pow((s - p.sHi) / (1 - p.sHi), p.m);
        return 1;
    }
    public double G(double s) {
        double x = Math.max(0, Math.min(1, s)) * NG; int i = (int) Math.min(NG - 1, Math.floor(x));
        return Gtab[i] + (x - i) * (Gtab[i + 1] - Gtab[i]);
    }
    public double etaCh(double pW) { return nonlinear ? p.etaCh0 - p.betaCh * pW / p.pChMaxW : p.etaCh0; }
    public double etaDis(double pW) { return nonlinear ? p.etaDis0 - p.betaDis * pW / p.pDisMaxW : p.etaDis0; }
    /** максимальна потужність заряду залежно від SoC (спадає вище 80 %) */
    public double pChMax(double s) {
        if (s <= 0.8) return p.pChMaxW;
        return p.pChMaxW * Math.max(0.15, (1 - s) / 0.2);
    }
    /** потужність заряду pW>0 з мережі, розряд pW<0 (віддана потужність). Повертає новий SoC. */
    public double next(double s, double uW, double dtH) {
        double e = 0;
        if (uW > 0) e = etaCh(uW) * uW * dtH;
        else if (uW < 0) e = uW * dtH / etaDis(-uW);
        return s + e / p.eNomWh;
    }
    /** вартість циклічного зносу переходу s→s2 при потужності |u| (2.11) */
    public double cycCost(double s, double s2, double uW) {
        if (!wear) return 0;
        double r = Math.abs(uW) / (uW > 0 ? p.pChMaxW : p.pDisMaxW);
        double phi = 1 + p.gamma * r * r;
        return p.kappa0() * p.eKwh() * phi * Math.abs(G(s2) - G(s));
    }
    /** надлишкове календарне старіння при високому SoC (2.12); постійну частину h0 виключено як безповоротну */
    public double calCost(double s, double dtH) {
        if (!wear || s <= p.sHi) return 0;
        double z = Math.pow((s - p.sHi) / (1 - p.sHi), 2);
        return p.h0() * p.alphaH * z * dtH;
    }
    /** штраф резерву (2.13) */
    public double resCost(double s, double sRes) {
        return p.wRes * p.eKwh() * Math.max(0, sRes - s);
    }

    /** Приводить команду до допустимої: потужності, поточне навантаження, межі SoC. */
    public double clip(double s, double uW, double loadW) {
        if (uW > 0) {
            uW = Math.min(uW, pChMax(s));
            if (next(s, uW, 1e-9) > p.socMax) return 0;
            return fit(s, uW, p.socMax, true, dtHolder);
        } else if (uW < 0) {
            uW = -Math.min(-uW, Math.min(loadW, p.pDisMaxW));
            return fit(s, uW, p.socMin, false, dtHolder);
        }
        return 0;
    }
    public double dtHolder = 1.0;
    /** зменшує |u| так, щоб не вийти за межу (бісекція). */
    public double fit(double s, double u, double bound, boolean up, double dt) {
        double s2 = next(s, u, dt);
        if (up ? s2 <= bound : s2 >= bound) return u;
        double lo = 0, hi = 1;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2, s3 = next(s, u * mid, dt);
            if (up ? s3 <= bound : s3 >= bound) lo = mid; else hi = mid;
        }
        return u * lo;
    }
}
