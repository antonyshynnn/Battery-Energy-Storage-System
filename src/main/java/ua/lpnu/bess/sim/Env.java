package ua.lpnu.bess.sim;

/** Часові ряди експерименту: ціна для споживача c_t (грн/кВт·год) і навантаження L_t (Вт). Перший відлік – 00:00 понеділка. */
public class Env {
    public final double dtH; public final double[] price, load;
    public Env(double dtH, double[] price, double[] load) { this.dtH = dtH; this.price = price; this.load = load; }
    public int n() { return price.length; }
    public int stepsPerDay() { return (int) Math.round(24 / dtH); }
    public double hourOfDay(int k) { return (k * dtH) % 24; }
    /** індекс кінця відомих цін: після аукціону РДН (13:00) відомі ціни до кінця наступної доби. */
    public int knownEnd(int k) {
        int d = (int) Math.floor(k * dtH / 24.0); int add = hourOfDay(k) >= 13 ? 2 : 1;
        return Math.min(n(), (d + add) * stepsPerDay());
    }
}
