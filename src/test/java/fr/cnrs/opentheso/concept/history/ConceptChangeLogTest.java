package fr.cnrs.opentheso.concept.history;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConceptChangeLogTest {

    @Test
    void normalizesTheActionsOfTheFormerHistoryTables() {
        assertEquals("ADD", ConceptChangeLog.normalizeAction("New"));
        assertEquals("ADD", ConceptChangeLog.normalizeAction("ADD"));
        assertEquals("DELETE", ConceptChangeLog.normalizeAction("delete"));
        assertEquals("DELETE", ConceptChangeLog.normalizeAction("DEL"));
        assertEquals("UPDATE", ConceptChangeLog.normalizeAction("update"));
        assertEquals("UPDATE", ConceptChangeLog.normalizeAction(null));
    }
}
