package com.nakul.flagship.domain;

import java.util.List;

public record ReportData(ReportSummary summary, List<ReasonCount> reasons, List<ReportRow> rows) {}