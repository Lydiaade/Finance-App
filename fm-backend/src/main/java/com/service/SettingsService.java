package com.service;

import com.dto.AppSettings;
import com.repository.AppSettingsRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    @Autowired
    private AppSettingsRepository appSettingsRepository;

    // The defaults until anything is saved; reading never creates the row.
    public AppSettings getSettings() {
        return appSettingsRepository.findById(AppSettings.ID).orElseGet(AppSettings::new);
    }

    @Transactional
    public AppSettings setCarryOverBudgets(boolean carryOverBudgets) {
        AppSettings settings = getSettings();
        settings.setCarryOverBudgets(carryOverBudgets);
        return appSettingsRepository.save(settings);
    }
}
