package br.com.loja.erp.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** CSV no padrao brasileiro (separador ";", decimal ","), com BOM para abrir corretamente no Excel. */
public final class CsvWriter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private CsvWriter() {}

    public static String write(ReportTable t) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append(String.join(";", t.columns().stream().map(c -> escape(c.label())).toList())).append("\r\n");
        for (List<Object> row : t.rows()) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) {
                    sb.append(';');
                }
                sb.append(escape(format(row.get(i))));
            }
            sb.append("\r\n");
        }
        return sb.toString();
    }

    private static String format(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof BigDecimal b) {
            return b.toPlainString().replace('.', ',');
        }
        if (v instanceof LocalDate d) {
            return d.format(DATE);
        }
        if (v instanceof LocalDateTime d) {
            return d.format(DATETIME);
        }
        return v.toString();
    }

    /** Escapa aspas e neutraliza injecao de formulas (=, +, -, @) em planilhas. */
    private static String escape(String s) {
        String v = s;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !v.matches("^-?[0-9.,]+$")) {
            v = "'" + v;
        }
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
