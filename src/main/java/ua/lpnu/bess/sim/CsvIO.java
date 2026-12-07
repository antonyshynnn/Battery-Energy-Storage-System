package ua.lpnu.bess.sim;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Імпорт часових рядів із CSV та експорт результатів у CSV і JSON. Формат: заголовок + рядки «мітка_часу,значення». */
public class CsvIO {
    /** Читає значення другого стовпця; рядок заголовка пропускається; порожні та некоректні рядки дають IOException із номером рядка. */
    public static double[] readSeries(Path f) throws IOException {
        List<String> lines = Files.readAllLines(f); List<Double> v = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            String l = lines.get(i).trim(); if (l.isEmpty()) continue;
            String[] a = l.split("[,;]");
            if (a.length < 2) throw new IOException(f + ": рядок " + (i + 1) + ": очікується «мітка,значення»");
            try { double x = Double.parseDouble(a[1].trim().replace(',', '.')); if (Double.isNaN(x) || x < 0) throw new NumberFormatException(); v.add(x); }
            catch (NumberFormatException e) { throw new IOException(f + ": рядок " + (i + 1) + ": некоректне значення «" + a[1] + "»"); }
        }
        return v.stream().mapToDouble(Double::doubleValue).toArray();
    }
    public static Env readEnv(Path prices, Path load, double dtH) throws IOException {
        double[] p = readSeries(prices), l = readSeries(load);
        if (p.length != l.length) throw new IOException("довжини рядів цін (" + p.length + ") і навантаження (" + l.length + ") різні");
        return new Env(dtH, p, l);
    }
    public static void writeResultsCsv(Path f, List<Result> rs, double eKwh) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(f))) {
            w.println("strategy;energy_cost;cycle_wear;calendar_wear;net_cost;efc;max_solve_ms");
            for (Result r : rs) w.printf(Locale.US, "%s;%.2f;%.2f;%.2f;%.2f;%.2f;%.3f%n", r.name.replace(';', ','), r.energyCost, r.cycCost, r.calCost, r.net(), r.efc(eKwh), r.maxSolveMs);
        }
    }
    public static void writeResultsJson(Path f, List<Result> rs, double eKwh) throws IOException {
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 0; i < rs.size(); i++) { Result r = rs.get(i);
            sb.append(String.format(Locale.US, "  {\"strategy\":\"%s\",\"energyCost\":%.2f,\"cycleWear\":%.2f,\"calendarWear\":%.2f,\"netCost\":%.2f,\"efc\":%.2f,\"maxSolveMs\":%.3f}%s\n",
                r.name.replace("\"", "'"), r.energyCost, r.cycCost, r.calCost, r.net(), r.efc(eKwh), r.maxSolveMs, i < rs.size() - 1 ? "," : "")); }
        Files.writeString(f, sb.append("]\n").toString());
    }
    public static void writeSeries(Path f, String head, double[] v) throws IOException {
        StringBuilder sb = new StringBuilder("t;" + head + "\n"); for (int i = 0; i < v.length; i++) sb.append(i).append(';').append(String.format(Locale.US, "%.4f", v[i])).append('\n');
        Files.writeString(f, sb.toString());
    }
}
