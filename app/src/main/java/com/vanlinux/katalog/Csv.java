package com.vanlinux.katalog;

import java.util.ArrayList;
import java.util.List;

/** RFC 4180-style CSV with escaped quotes and multiline fields. */
public final class Csv {
    private Csv() {}
    public static String write(List<List<String>> rows) {
        StringBuilder out = new StringBuilder();
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) out.append(',');
                String s = row.get(i) == null ? "" : row.get(i);
                out.append('"').append(s.replace("\"", "\"\"")).append('"');
            }
            out.append("\r\n");
        }
        return out.toString();
    }
    public static List<List<String>> parse(String source) {
        if (source.startsWith("\uFEFF")) source = source.substring(1);
        char separator = detect(source);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < source.length() && source.charAt(i+1) == '"') { cell.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else cell.append(c);
            } else if (c == separator) {
                row.add(cell.toString()); cell.setLength(0); closed = false;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < source.length() && source.charAt(i+1) == '\n') i++;
                row.add(cell.toString()); rows.add(row); row = new ArrayList<>(); cell.setLength(0); closed = false;
            } else if (c == '"' && cell.length() == 0 && !closed) quoted = true;
            else if (closed || c == '"') throw new IllegalArgumentException("CSV: comillas inválidas");
            else cell.append(c);
        }
        if (quoted) throw new IllegalArgumentException("CSV: comilla sin cerrar");
        if (!row.isEmpty() || cell.length() > 0 || closed) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }
    private static char detect(String s) {
        boolean in = false;
        int commas = 0, semicolons = 0, tabs = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') in = !in;
            else if (!in) {
                if (c == '\n' || c == '\r') break;
                if (c == ',') commas++;
                if (c == ';') semicolons++;
                if (c == '\t') tabs++;
            }
        }
        return tabs > commas && tabs > semicolons ? '\t' : semicolons > commas ? ';' : ',';
    }
}
