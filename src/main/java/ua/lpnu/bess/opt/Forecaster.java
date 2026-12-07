package ua.lpnu.bess.opt;
import ua.lpnu.bess.sim.Env;
/** Прогноз навантаження (2.8): зважене середнє тієї самої години в ті самі дні тижня; за браку історії – попередні дні. */
public class Forecaster {
    public int weeks = 4; public double alpha = 0.7;
    public double[] loadFor(Env e, int k, int from, int to) { // кроки [from,to), виміряне до k (виключно)
        double[] r = new double[to - from]; int spd = e.stepsPerDay();
        for (int t = from; t < to; t++) {
            double sw = 0, w = 0;
            for (int j = 1; j <= weeks; j++) { int idx = t - 7 * j * spd; if (idx >= 0 && idx < k) { double wj = Math.pow(alpha, j - 1); sw += wj * e.load[idx]; w += wj; } }
            if (w == 0) for (int j = 1; j <= 7; j++) { int idx = t - j * spd; if (idx >= 0 && idx < k) { double wj = Math.pow(alpha, j - 1); sw += wj * e.load[idx]; w += wj; } }
            r[t - from] = w > 0 ? sw / w : 200;
        }
        return r;
    }
    /** ціни: відомі до knownEnd, далі – середнє тієї самої години за доступні попередні доби. */
    public double[] priceFor(Env e, int k, int from, int to) {
        double[] r = new double[to - from]; int spd = e.stepsPerDay(), ke = e.knownEnd(k);
        for (int t = from; t < to; t++) {
            if (t < ke) { r[t - from] = e.price[t]; continue; }
            double s = 0; int c = 0;
            for (int j = 1; j <= 7; j++) { int idx = t - j * spd; if (idx >= 0 && idx < ke && idx < k + 0 + spd * 2) { if (idx <= k || idx < ke) { s += e.price[idx]; c++; } } }
            r[t - from] = c > 0 ? s / c : e.price[Math.min(k, e.n() - 1)];
        }
        return r;
    }
}
