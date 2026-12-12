package com.nakul.flagship.web;

import com.nakul.flagship.domain.Environment;
import com.nakul.flagship.domain.Flag;
import com.nakul.flagship.domain.FlagForm;
import com.nakul.flagship.domain.FlagState;
import com.nakul.flagship.domain.Segment;
import com.nakul.flagship.repository.FlagRepository;
import com.nakul.flagship.repository.LookupRepository;
import com.nakul.flagship.service.FlagService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Requirement 1: create, edit and delete flags.
 *
 *   GET  /flags              list every flag
 *   GET  /flags/new          empty form
 *   POST /flags              create
 *   GET  /flags/{id}/edit    form filled with the flag's current data
 *   POST /flags/{id}         update
 *   POST /flags/{id}/delete  delete
 */
@Controller
public class FlagController {

    private static final Set<String> RULE_TYPES = Set.of("ALLOW", "BLOCK");

    private final FlagRepository flagRepository;
    private final LookupRepository lookups;
    private final FlagService flagService;

    public FlagController(FlagRepository flagRepository, LookupRepository lookups,
                          FlagService flagService) {
        this.flagRepository = flagRepository;
        this.lookups = lookups;
        this.flagService = flagService;
    }

    // ------------------------------------------------------------------- list

    @GetMapping("/flags")
    public String list(Model model) {
        model.addAttribute("flags", flagRepository.findAll());
        model.addAttribute("environments", lookups.findEnvironments());
        model.addAttribute("states", flagRepository.findAllStates());
        model.addAttribute("rules", flagRepository.findRuleSummaries());
        return "flags/list";
    }

    // ----------------------------------------------------------------- create

    @GetMapping("/flags/new")
    public String newForm(Model model) {
        List<Environment> environments = lookups.findEnvironments();
        return showForm(model, FlagForm.blank(environments), environments, List.of());
    }

    @PostMapping("/flags")
    public String create(@RequestParam Map<String, String> params, Model model,
                         RedirectAttributes redirect) {
        List<Environment> environments = lookups.findEnvironments();
        FlagForm form = readForm(params, environments, lookups.findSegments());
        form.setKey(params.getOrDefault("key", "").trim().toLowerCase());

        List<String> errors = validate(form);
        if (!errors.isEmpty()) {
            return showForm(model, form, environments, errors);
        }
        try {
            flagService.create(form);
        } catch (DuplicateKeyException e) {
            return showForm(model, form, environments,
                            List.of("A flag with the key \"" + form.getKey() + "\" already exists."));
        } catch (DataIntegrityViolationException e) {
            return showForm(model, form, environments,
                            List.of("The database rejected this flag: " + e.getMostSpecificCause().getMessage()));
        }
        redirect.addFlashAttribute("message", "Created flag \"" + form.getKey() + "\".");
        return "redirect:/flags";
    }

    // ------------------------------------------------------------------- edit

    @GetMapping("/flags/{id}/edit")
    public String editForm(@PathVariable int id, Model model, RedirectAttributes redirect) {
        Optional<Flag> found = flagRepository.findById(id);
        if (found.isEmpty()) {
            redirect.addFlashAttribute("message", "That flag no longer exists.");
            return "redirect:/flags";
        }
        Flag flag = found.get();
        List<Environment> environments = lookups.findEnvironments();

        FlagForm form = FlagForm.blank(environments);   // a default state for every environment...
        form.setId(flag.id());
        form.setKey(flag.key());
        form.setName(flag.name());
        form.setDescription(flag.description() == null ? "" : flag.description());
        form.setDefaultValue(flag.defaultValue());
        form.getStates().putAll(flagRepository.findStates(id));   // ...overwritten by the saved ones
        form.setRules(flagRepository.findRules(id));

        return showForm(model, form, environments, List.of());
    }

    @PostMapping("/flags/{id}")
    public String update(@PathVariable int id, @RequestParam Map<String, String> params,
                         Model model, RedirectAttributes redirect) {
        Optional<Flag> existing = flagRepository.findById(id);
        if (existing.isEmpty()) {
            redirect.addFlashAttribute("message", "That flag no longer exists.");
            return "redirect:/flags";
        }
        List<Environment> environments = lookups.findEnvironments();
        FlagForm form = readForm(params, environments, lookups.findSegments());
        form.setId(id);
        form.setKey(existing.get().key());   // the key can't be changed after creation

        List<String> errors = validate(form);
        if (!errors.isEmpty()) {
            return showForm(model, form, environments, errors);
        }
        flagService.update(id, form);
        redirect.addFlashAttribute("message", "Saved flag \"" + form.getKey() + "\".");
        return "redirect:/flags";
    }

    // ----------------------------------------------------------------- delete

    @PostMapping("/flags/{id}/delete")
    public String delete(@PathVariable int id, RedirectAttributes redirect) {
        boolean deleted = flagService.delete(id);
        redirect.addFlashAttribute("message", deleted ? "Flag deleted." : "That flag no longer exists.");
        return "redirect:/flags";
    }

    // ---------------------------------------------------------------- helpers

    private String showForm(Model model, FlagForm form, List<Environment> environments,
                            List<String> errors) {
        model.addAttribute("form", form);
        model.addAttribute("environments", environments);
        model.addAttribute("segments", lookups.findSegments());
        model.addAttribute("errors", errors);
        return "flags/form";
    }

    private FlagForm readForm(Map<String, String> params, List<Environment> environments,
                              List<Segment> segments) {
        FlagForm form = new FlagForm();
        form.setName(params.getOrDefault("name", "").trim());
        form.setDescription(params.getOrDefault("description", "").trim());
        form.setDefaultValue(params.containsKey("defaultValue"));

        for (Environment env : environments) {
            boolean enabled = params.containsKey("enabled_" + env.id());
            int rollout = parsePercent(params.get("rollout_" + env.id()));
            form.getStates().put(env.id(), new FlagState(env.id(), enabled, rollout));
        }
        for (Segment segment : segments) {
            String ruleType = params.getOrDefault("rule_" + segment.id(), "");
            if (RULE_TYPES.contains(ruleType)) {
                form.getRules().put(segment.id(), ruleType);
            }
        }
        return form;
    }

    private static int parsePercent(String raw) {
        try {
            int value = Integer.parseInt(raw == null ? "0" : raw.trim());
            return Math.max(0, Math.min(100, value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static List<String> validate(FlagForm form) {
        List<String> errors = new ArrayList<>();
        if (!form.getKey().matches("[a-z0-9][a-z0-9-]{0,63}")) {
            errors.add("Key must be 1-64 characters: lowercase letters, digits and dashes, "
                     + "starting with a letter or digit.");
        }
        if (form.getName().isEmpty()) {
            errors.add("Name is required.");
        } else if (form.getName().length() > 128) {
            errors.add("Name must be 128 characters or fewer.");
        }
        return errors;
    }
}
