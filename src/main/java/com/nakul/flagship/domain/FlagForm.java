package com.nakul.flagship.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the create/edit form submits in one object: the flags row, plus one
 * flag_states row per environment and one optional flag_rules row per segment.
 * Plain getters and setters so Thymeleaf can read it as a bean.
 */
public class FlagForm {

    private Integer id;                 // null when creating a new flag
    private String key = "";
    private String name = "";
    private String description = "";
    private boolean defaultValue;
    private Map<Integer, FlagState> states = new LinkedHashMap<>();  // environmentId -> state
    private Map<Integer, String> rules = new LinkedHashMap<>();      // segmentId -> ALLOW / BLOCK

    /** A blank form: the flag starts off, at 0%, in every environment. */
    public static FlagForm blank(List<Environment> environments) {
        FlagForm form = new FlagForm();
        for (Environment env : environments) {
            form.states.put(env.id(), new FlagState(env.id(), false, 0));
        }
        return form;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isDefaultValue() { return defaultValue; }
    public void setDefaultValue(boolean defaultValue) { this.defaultValue = defaultValue; }

    public Map<Integer, FlagState> getStates() { return states; }
    public void setStates(Map<Integer, FlagState> states) { this.states = states; }

    public Map<Integer, String> getRules() { return rules; }
    public void setRules(Map<Integer, String> rules) { this.rules = rules; }
}
