package ua.lpnu.bess.device;

import java.io.IOException;

/** Єдиний інтерфейс до накопичувача будь-якого бренду (розділ 2.4). Ядро алгоритму від конкретного API не залежить. */
public interface DeviceAdapter {
    record Capabilities(double eNomWh, double pChMaxW, double pDisMaxW, boolean powerAdjustable) {}
    record State(double soc, double chargeW, double dischargeW, double loadW, long epochMs) {}
    enum Mode { IDLE, CHARGE, DISCHARGE }
    record Command(Mode mode, double powerW) {
        public static Command fromSetpoint(double uW) { return uW > 1 ? new Command(Mode.CHARGE, uW) : uW < -1 ? new Command(Mode.DISCHARGE, -uW) : new Command(Mode.IDLE, 0); }
    }
    Capabilities capabilities();
    State readState() throws IOException;
    void apply(Command c) throws IOException;
}
