package ua.lpnu.bess.opt;
/** Результат розв'язання DP на горизонті. */
public class Plan {
    public double[] u;      // команди, Вт (+ заряд, − розряд)
    public double[] soc;    // траєкторія SoC (довжина H+1)
    public double cost;     // очікувана вартість, грн
    public double[][] V;    // функція цінності [t][вузол] (для візуалізації)
    public double[] grid;   // вузли SoC
    public long nanos;
}
