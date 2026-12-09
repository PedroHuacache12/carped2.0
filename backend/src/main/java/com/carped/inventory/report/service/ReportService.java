package com.carped.inventory.report.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface ReportService {
    record ReportInfo(String name, String title, List<String> params) {}
    record Table(String name, String title, List<String> columns, List<List<Object>> rows) {}

    Map<String, Object> dashboard();
    List<ReportInfo> catalog();
    Table run(String name, LocalDate from, LocalDate to, Integer days);
    String toCsv(Table table);
}
