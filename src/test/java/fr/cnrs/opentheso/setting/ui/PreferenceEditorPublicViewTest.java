package fr.cnrs.opentheso.setting.ui;

import fr.cnrs.opentheso.setting.fixtures.SettingTestFixtures;
import fr.cnrs.opentheso.setting.mapper.SettingMapper;
import fr.cnrs.opentheso.setting.model.ThesaurusPreferences;
import fr.cnrs.opentheso.shared.persistence.PreferencesEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferenceEditorPublicViewTest {

    @Test
    void historicalPreferences_defaultToProWithSwitchAllowed() {
        ThesaurusPreferences prefs = SettingTestFixtures.samplePreferences();
        assertEquals("pro", prefs.publicViewModeOrDefault());
        assertTrue(prefs.allowViewSwitch());
    }

    @Test
    void editor_roundTripsPublicViewSettings() {
        PreferenceEditor editor = PreferenceEditor.from(SettingTestFixtures.samplePreferences());
        editor.setPublicViewMode("public");
        editor.setAllowViewSwitch(false);

        ThesaurusPreferences saved = editor.toModel("TH1");

        assertEquals("public", saved.publicViewModeOrDefault());
        assertFalse(saved.allowViewSwitch());
        PreferenceEditor reloaded = PreferenceEditor.from(saved);
        assertEquals("public", reloaded.getPublicViewMode());
        assertFalse(reloaded.isAllowViewSwitch());
    }

    @Test
    void editor_rejectsUnknownMode() {
        PreferenceEditor editor = PreferenceEditor.from(SettingTestFixtures.samplePreferences());
        editor.setPublicViewMode("<script>");
        assertEquals("pro", editor.toModel("TH1").publicViewMode());
    }

    @Test
    void flagSnapshot_restoresAllowViewSwitch() {
        PreferenceEditor editor = PreferenceEditor.from(SettingTestFixtures.samplePreferences());
        PreferenceFlagSnapshot.apply(editor, "allowViewSwitch=false");
        assertFalse(editor.isAllowViewSwitch());
    }

    @Test
    void mapper_writesAndReadsColumns_nullColumnsMeanHistoricalBehaviour() {
        PreferencesEntity entity = SettingTestFixtures.samplePreferencesEntity();
        assertEquals("pro", SettingMapper.toPreferences(entity, List.of()).publicViewModeOrDefault());
        assertTrue(SettingMapper.toPreferences(entity, List.of()).allowViewSwitch(), "colonne vide : bascule permise");

        PreferenceEditor editor = PreferenceEditor.from(SettingTestFixtures.samplePreferences());
        editor.setPublicViewMode("public");
        editor.setAllowViewSwitch(false);
        SettingMapper.applyPreferences(entity, editor.toModel("TH1"));

        assertEquals("public", entity.getPublicViewMode());
        assertEquals(Boolean.FALSE, entity.getAllowViewSwitch());
    }
}
