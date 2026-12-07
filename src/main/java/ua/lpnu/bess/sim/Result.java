package ua.lpnu.bess.sim;
/** Підсумкові показники прогону. */
public class Result {
    public String name; public double energyCost, cycCost, calCost, resCost, throughputKwh, maxSolveMs, avgSolveMs; public int steps; public double servedKwh, unservedKwh, outageLoadKwh;
    public double[] socTrace, uTrace, stepNet;
    public double net() { return energyCost + cycCost + calCost + resCost; }
    public double efc(double eKwh) { return throughputKwh / eKwh; }
}
