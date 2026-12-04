package fr.cnrs.opentheso.toolbox.ui;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewThesaurusEditorTest {

    @Test
    void empty_initializesDefaults() {
        var editor = NewThesaurusEditor.empty();

        assertEquals("", editor.getTitle());
        assertNull(editor.getSelectedLanguage());
        assertEquals("", editor.getSelectedProjectId());
        assertEquals("", editor.getOrganization());
        assertEquals("", editor.getSubject());
        assertEquals(false, editor.isPrivateThesaurus());
        assertTrue(editor.isMaster());
    }

    @Test
    void toRequest_mapsBlankProjectToNull() {
        var editor = NewThesaurusEditor.empty();
        editor.setTitle("  Mon thésaurus  ");
        editor.setSelectedLanguage("fr");
        editor.setSelectedProjectId("");
        editor.setOrganization("  CNRS  ");

        var request = editor.toRequest();

        assertEquals("Mon thésaurus", request.title());
        assertEquals("fr", request.language());
        assertNull(request.projectId());
        assertEquals("CNRS", request.organization());
        assertTrue(request.master());
        assertEquals("", request.subject());
    }

    @Test
    void toRequest_parsesProjectId() {
        var editor = NewThesaurusEditor.empty();
        editor.setTitle("Test");
        editor.setSelectedLanguage("en");
        editor.setSelectedProjectId("42");

        var request = editor.toRequest();

        assertEquals(42, request.projectId());
        assertEquals(List.of(), request.languages());
    }
}
