package ua.lpnu.bess.opt;
import ua.lpnu.bess.sim.Env;
/** Стратегія керування: повертає команду u (Вт; + заряд з мережі, − розряд на навантаження) на крок k. */
public interface Controller {
    String name();
    double decide(Env e, int k, double soc);
    default double lastSolveMs() { return 0; }
}
