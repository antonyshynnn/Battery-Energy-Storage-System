package ua.lpnu.bess.device;

import ua.lpnu.bess.model.Battery;

/** Імітація пристрою для налагодження без обладнання. */
public class SimulatedDevice implements DeviceAdapter {
    final Battery b; public double soc; double loadW, u; final double dtH; public int applied;
    public SimulatedDevice(Battery b, double soc0, double dtH) { this.b = b; this.soc = soc0; this.dtH = dtH; b.dtHolder = dtH; }
    public void setLoad(double w) { loadW = w; }
    public Capabilities capabilities() { return new Capabilities(b.p.eNomWh, b.p.pChMaxW, b.p.pDisMaxW, true); }
    public State readState() { return new State(soc, Math.max(0, u), Math.max(0, -u), loadW, System.currentTimeMillis()); }
    public void apply(Command c) {
        double want = switch (c.mode()) { case CHARGE -> c.powerW(); case DISCHARGE -> -c.powerW(); default -> 0; };
        u = b.clip(soc, want, loadW); soc = Math.max(b.p.socMin, Math.min(b.p.socMax, b.next(soc, u, dtH))); applied++;
    }
}
