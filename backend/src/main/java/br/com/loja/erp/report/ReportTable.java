package br.com.loja.erp.report;

import java.util.List;
import java.util.Map;

/** Tabela generica de relatorio: usada pela tela e pela exportacao CSV. */
public record ReportTable(String type, String title, String description, List<Column> columns,
                          List<List<Object>> rows, Map<String, Object> totals, boolean truncated) {

    /** kind: text, money, int, date, datetime. */
    public record Column(String key, String label, String kind) {}
}
