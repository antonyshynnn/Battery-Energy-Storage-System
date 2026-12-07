package ua.lpnu.bess.sim;

import java.util.Random;

/** Синтетичні ряди для відтворюваних експериментів за відсутності реальних даних. Форма цін відповідає структурі граничних цін РДН. */
public class Synthetic {
    /** Оптова ціна РДН, грн/кВт·год, з урахуванням граничних цін (5,6; 6,9; 15 грн/кВт·год за зонами доби). */
    static double cap(double h) { return (h >= 17 && h < 23) ? 15.0 : (h >= 7 && h < 11) || h >= 23 ? 6.9 : 5.6; }
    static double shape(double h) {
        if (h < 6) return 3.6; if (h < 7) return 4.4; if (h < 11) return 5.6; if (h < 17) return 3.4;
        if (h < 23) return 8.5 + 1.5 * Math.sin((h - 17) / 6 * Math.PI); return 5.0;
    }
    /** @param scarcityProb частка «дефіцитних» діб із підвищеним вечірнім піком */
    public static Env make(int days, double dtH, long seed, double scarcityProb, double mkt, double dist, double vat) {
        Random r = new Random(seed); int spd = (int) Math.round(24 / dtH), n = days * spd;
        double[] c = new double[n], L = new double[n];
        for (int d = 0; d < days; d++) {
            boolean weekend = d % 7 >= 5; boolean scarce = r.nextDouble() < scarcityProb;
            double dayF = (weekend ? 0.9 : 1.0) * (0.85 + 0.3 * r.nextDouble()), peakF = scarce ? 1.0 + 0.5 * r.nextDouble() : 1.0;
            double[] hourLoad = new double[24];
            for (int s = 0; s < spd; s++) {
                int k = d * spd + s; double h = s * dtH;
                double pi = shape(h) * dayF * (1 + 0.06 * r.nextGaussian());
                if (h >= 17 && h < 23) pi *= peakF;
                pi = Math.max(0.5, Math.min(cap(h), pi));
                c[k] = (mkt * pi + dist) * (1 + vat);
            }
            for (int s = 0; s < spd; s++) {
                int k = d * spd + s; double h = s * dtH, base = 90;
                if (h >= 6.5 && h < 9) base = 260; else if (h >= 9 && h < 17) base = weekend ? 220 : 130;
                else if (h >= 17.5 && h < 22.5) base = 380; else if (h >= 22.5) base = 160;
                double spike = r.nextDouble() < 0.12 * dtH * 2 ? 150 + 200 * r.nextDouble() : 0;
                L[k] = Math.max(40, Math.min(560, base * (1 + 0.15 * r.nextGaussian()) + spike));
            }
        }
        return new Env(dtH, c, L);
    }
}
