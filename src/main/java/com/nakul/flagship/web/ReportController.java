package com.nakul.flagship.web;

import com.nakul.flagship.domain.Environment;
import com.nakul.flagship.domain.ReportData;
import com.nakul.flagship.domain.ReportFilter;
import com.nakul.flagship.repository.FlagRepository;
import com.nakul.flagship.repository.LookupRepository;
import com.nakul.flagship.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

@Controller
public class ReportController {

    private final LookupRepository lookups;
    private final FlagRepository flagRepository;
    private final ReportService reportService;

    public ReportController(LookupRepository lookups, FlagRepository flagRepository,
                            ReportService reportService) {
        this.lookups = lookups;
        this.flagRepository = flagRepository;
        this.reportService = reportService;
    }

    @GetMapping("/report")
    public String report(
            @RequestParam(required = false) Integer environmentId,
            @RequestParam(required = false) Integer flagId,
            @RequestParam(required = false) Integer segmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Model model) {

        List<Environment> environments = lookups.findEnvironments();
        model.addAttribute("environments", environments);
        model.addAttribute("flags", flagRepository.findAll());
        model.addAttribute("segments", lookups.findSegments());

        Integer requested = environmentId;
        boolean valid = requested != null && environments.stream().anyMatch(e -> e.id() == requested);
        int envId = valid ? requested : environments.get(environments.size() - 1).id();
        if (to == null)   to = LocalDate.now();
        if (from == null) from = to.minusDays(29);
        if (from.isAfter(to)) { LocalDate t = from; from = to; to = t; }

        ReportFilter filter = new ReportFilter(envId, flagId, segmentId, from, to);
        ReportData data = reportService.build(filter);
        model.addAttribute("filter", filter);
        model.addAttribute("summary", data.summary());
        model.addAttribute("reasons", data.reasons());
        model.addAttribute("rows", data.rows());
        return "report";
    }
}
