package ua.lpnu.bess.model;

/** Параметри накопичувача та моделі зносу (розділ 2, формули 2.2–2.13). Одиниці: Вт, Вт·год, грн. */
public class BatteryParams {
    public double eNomWh = 720;
    public double socMin = 0.05, socMax = 1.0;
    public double pChMaxW = 660, pDisMaxW = 600;
    public double etaCh0 = 0.93, betaCh = 0.08, etaDis0 = 0.93, betaDis = 0.08;
    public double p0W = 6;                 // власне споживання в очікуванні
    public double cBat = 25000;            // вартість заміни акумулятора, грн
    public double rho = 0;                 // залишкова вартість
    public double nRef = 800;              // повних циклів до 80 % ємності
    public double sLo = 0.2, sHi = 0.8;    // рекомендоване вікно
    public double aLo = 3.0, aHi = 1.5, m = 2.0; // форма щільності зносу g(s)
    public double gamma = 0.3;             // множник зносу від потужності
    public double calendarYears = 10;      // для h0
    public double alphaH = 5.0;            // підсилення календарного старіння при високому SoC
    public double wRes = 0;                // вага резерву, грн/кВт·год

    public BatteryParams copy() {
        try { return (BatteryParams) clone0(); } catch (Exception e) { throw new RuntimeException(e); }
    }
    private Object clone0() throws Exception {
        BatteryParams p = new BatteryParams();
        for (var f : BatteryParams.class.getFields()) f.set(p, f.get(this));
        return p;
    }
    public double eKwh() { return eNomWh / 1000.0; }
    /** κ0, грн/кВт·год відданої енергії (2.9). */
    public double kappa0() { return cBat * (1 - rho) / (nRef * eKwh()); }
    /** базова календарна вартість, грн/год. */
    public double h0() { return cBat * (1 - rho) / (calendarYears * 8760.0); }
}
