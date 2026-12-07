package ua.lpnu.bess.app;

import java.io.*;
import java.util.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.*;

/** Окупність і NPV для сценаріїв із додатною економією (завдання 7 МКР). */
public class Experiments3 {
    public static void main(String[] a) throws Exception {
        Env e1 = Synthetic.make(90, 1.0, 42, 0.30, 1.0, 1.0, 0.20); Env e = Experiments2.scale(e1, 5); int spd = 24, from = 14 * spd;
        try (PrintWriter w = new PrintWriter("out/results/e10_payback.csv")) {
            w.println("c_bat,kappa0,days,gross_energy_saving,wear_cost,net_saving,efc,annual_gross,annual_net,lifetime_years,simple_payback_years,npv_10y_r15");
            for (double cb : new double[]{20000, 30000, 45000, 60000}) {
                BatteryParams p = Experiments2.stationary(cb); Battery truth = new Battery(p); truth.dtHolder = 1;
                Result r0 = Simulator.run(e, truth, new Controllers.NoBattery(), 0.5, from, e.n(), false, null);
                Result r = Simulator.run(e, truth, new Controllers.RollingDp("dp", truth), 0.5, from, e.n(), false, null);
                double days = (e.n() - from) / 24.0, gross = r0.energyCost - r.energyCost, wear = r.cycCost + r.calCost, net = gross - wear, f = 365 / days;
                double efcY = r.efc(p.eKwh()) * f, life = Math.min(p.calendarYears, p.nRef / Math.max(1e-9, efcY));
                double payback = gross * f > 0 ? cb / (gross * f) : Double.POSITIVE_INFINITY;
                double npv = -cb; for (int y = 1; y <= 10; y++) npv += gross * f / Math.pow(1.15, y);
                w.printf(Locale.US, "%.0f,%.2f,%.0f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.1f,%.1f,%.0f%n", cb, p.kappa0(), days, gross, wear, net, r.efc(p.eKwh()), gross * f, net * f, life, payback, npv);
            }
        }
    }
}
