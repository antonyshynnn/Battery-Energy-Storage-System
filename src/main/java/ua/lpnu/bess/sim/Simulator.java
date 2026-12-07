package ua.lpnu.bess.sim;

import ua.lpnu.bess.model.Battery;
import ua.lpnu.bess.opt.Controller;

/** Імітація об'єкта керування: «істинна» модель накопичувача застосовує команду стратегії й нараховує вартість. */
public class Simulator {
    public static Result run(Env e, Battery truth, Controller c, double soc0, int from, int to, boolean keepTrace, double[] sRes) {
        Result r = new Result(); r.name = c.name(); double soc = soc0; truth.dtHolder = e.dtH;
        boolean none = c instanceof ua.lpnu.bess.opt.Controllers.NoBattery;
        if (keepTrace) { r.socTrace = new double[to - from + 1]; r.uTrace = new double[to - from]; r.socTrace[0] = soc; }
        double sumMs = 0; r.stepNet = new double[to - from];
        for (int k = from; k < to; k++) {
            double u = none ? 0 : truth.clip(soc, c.decide(e, k, soc), e.load[k]);
            double s2 = none ? soc : Math.max(truth.p.socMin, Math.min(truth.p.socMax, truth.next(soc, u, e.dtH)));
            double pg = Math.max(0, e.load[k] + u + (none ? 0 : truth.p.p0W));
            r.energyCost += e.price[k] * pg * e.dtH / 1000.0;
            if (!none) {
                r.cycCost += truth.cycCost(soc, s2, u); r.calCost += truth.calCost(s2, e.dtH);
                if (sRes != null) r.resCost += truth.resCost(s2, sRes[k % e.stepsPerDay()]);
                if (u < 0) r.throughputKwh += -u * e.dtH / truth.etaDis(-u) / 1000.0;
            }
            r.stepNet[k - from] = r.net(); sumMs += c.lastSolveMs(); r.maxSolveMs = Math.max(r.maxSolveMs, c.lastSolveMs());
            soc = s2; if (keepTrace) { r.socTrace[k - from + 1] = soc; r.uTrace[k - from] = u; }
        }
        r.steps = to - from; r.avgSolveMs = sumMs / Math.max(1, r.steps); return r;
    }

    /** Прогін із відключеннями мережі: out[k]=true – мережі немає, навантаження покриває лише накопичувач. */
    public static Result runOutage(Env e, Battery truth, Controller c, double soc0, int from, int to, boolean[] out) {
        Result r = new Result(); r.name = c.name(); double soc = soc0; truth.dtHolder = e.dtH;
        boolean none = c instanceof ua.lpnu.bess.opt.Controllers.NoBattery;
        for (int k = from; k < to; k++) {
            double u, s2;
            if (out[k]) {
                double need = e.load[k]; r.outageLoadKwh += need * e.dtH / 1000.0;
                u = none ? 0 : truth.clip(soc, -Math.min(need, truth.p.pDisMaxW), need);
                s2 = none ? soc : Math.max(truth.p.socMin, Math.min(truth.p.socMax, truth.next(soc, u, e.dtH)));
                double served = -u * e.dtH / 1000.0; r.servedKwh += served; r.unservedKwh += need * e.dtH / 1000.0 - served;
                if (!none) { r.cycCost += truth.cycCost(soc, s2, u); r.calCost += truth.calCost(s2, e.dtH); if (u < 0) r.throughputKwh += -u * e.dtH / truth.etaDis(-u) / 1000.0; }
            } else {
                u = none ? 0 : truth.clip(soc, c.decide(e, k, soc), e.load[k]);
                s2 = none ? soc : Math.max(truth.p.socMin, Math.min(truth.p.socMax, truth.next(soc, u, e.dtH)));
                double pg = Math.max(0, e.load[k] + u + (none ? 0 : truth.p.p0W));
                r.energyCost += e.price[k] * pg * e.dtH / 1000.0;
                if (!none) { r.cycCost += truth.cycCost(soc, s2, u); r.calCost += truth.calCost(s2, e.dtH); if (u < 0) r.throughputKwh += -u * e.dtH / truth.etaDis(-u) / 1000.0; }
            }
            soc = s2;
        }
        r.steps = to - from; return r;
    }
}
