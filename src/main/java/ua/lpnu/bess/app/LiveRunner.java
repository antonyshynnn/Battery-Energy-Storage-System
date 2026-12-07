package ua.lpnu.bess.app;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;
import ua.lpnu.bess.device.DeviceAdapter;
import ua.lpnu.bess.device.DeviceAdapter.*;
import ua.lpnu.bess.model.*;
import ua.lpnu.bess.opt.*;
import ua.lpnu.bess.sim.Env;

/** Цикл керування: планувальник → ціни → прогноз → ДП → команда через адаптер; безпечний режим при збоях (розділ 2.4.3). */
public class LiveRunner {
    static final Logger LOG = Logger.getLogger("bess");
    final DeviceAdapter dev; final Battery model; final Env env; final int startK; public int k; int failures; boolean safe;
    final Controllers.RollingDp ctl; public final List<String> log = new ArrayList<>();
    public int maxFailures = 3;

    public LiveRunner(DeviceAdapter dev, Battery model, Env env, int startK) {
        this.dev = dev; this.model = model; this.env = env; this.k = startK; this.startK = startK; this.ctl = new Controllers.RollingDp("live", model);
    }
    /** один такт; повертає false, якщо система в безпечному режимі */
    public boolean tick() {
        if (safe) return false;
        try {
            State s = dev.readState();
            double u = ctl.decide(env, k, s.soc());
            u = model.clip(s.soc(), u, env.load[k]); // незалежна перевірка меж перед командою
            Command c = Command.fromSetpoint(u); dev.apply(c); failures = 0;
            log.add(String.format(Locale.US, "k=%d soc=%.3f price=%.2f cmd=%s %.0fW solve=%.1fms", k, s.soc(), env.price[k], c.mode(), c.powerW(), ctl.lastSolveMs()));
            k++; return true;
        } catch (IOException ex) {
            failures++; LOG.warning("збій такту: " + ex.getMessage());
            if (failures >= maxFailures) { safe = true; log.add("БЕЗПЕЧНИЙ РЕЖИМ після " + failures + " збоїв: нові команди не надсилаються"); }
            return false;
        }
    }
    public boolean isSafe() { return safe; }
    /** запуск за планувальником із періодом periodSec */
    public ScheduledExecutorService start(long periodSec) {
        ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor();
        ses.scheduleAtFixedRate(() -> { try { tick(); } catch (RuntimeException e) { LOG.severe(e.toString()); } }, 0, periodSec, TimeUnit.SECONDS);
        return ses;
    }
}
