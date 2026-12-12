package com.nakul.flagship.service;

import com.nakul.flagship.domain.FlagForm;
import com.nakul.flagship.domain.FlagState;
import com.nakul.flagship.repository.FlagRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class FlagService {

    private final FlagRepository flags;

    public FlagService(FlagRepository flags) {
        this.flags = flags;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int create(FlagForm form) {
        int id = flags.insert(form);
        writeStatesAndRules(id, form);
        return id;
    }

    /** Returns false if the flag no longer exists. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean update(int id, FlagForm form) {
        if (flags.update(id, form) == 0) {
            return false;
        }
        writeStatesAndRules(id, form);
        return true;
    }

    /** Returns false if the flag no longer exists. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean delete(int id) {
        return flags.delete(id) > 0;
    }

    private void writeStatesAndRules(int flagId, FlagForm form) {
        for (FlagState state : form.getStates().values()) {
            flags.upsertState(flagId, state);
        }
        // Replace the rule set: remove the old rules, insert the ones submitted.
        flags.deleteRules(flagId);
        for (Map.Entry<Integer, String> rule : form.getRules().entrySet()) {
            flags.insertRule(flagId, rule.getKey(), rule.getValue());
        }
    }
}
