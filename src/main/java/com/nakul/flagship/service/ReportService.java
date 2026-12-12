package com.nakul.flagship.service;

import com.nakul.flagship.domain.ReportData;
import com.nakul.flagship.domain.ReportFilter;
import com.nakul.flagship.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final ReportRepository reports;

    public ReportService(ReportRepository reports) { this.reports = reports; }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReportData build(ReportFilter filter) {
        return new ReportData(reports.findSummary(filter),
                reports.findReasonBreakdown(filter),
                reports.findRows(filter));
    }
}