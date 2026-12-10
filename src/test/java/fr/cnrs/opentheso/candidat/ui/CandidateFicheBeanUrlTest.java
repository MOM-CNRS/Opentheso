package fr.cnrs.opentheso.candidat.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CandidateFicheBeanUrlTest {

    @Test
    void candidateUrl_opensTheCandidateFicheOfTheThesaurus() {
        assertEquals("https://opentheso.example.fr/opentheso/?idc=358236&idt=th12",
                CandidateFicheBean.candidateUrl("https://opentheso.example.fr/opentheso/", "th12", "358236"));
    }

    @Test
    void candidateUrl_encodesIdsAndIsEmptyWithoutIds() {
        assertEquals("http://localhost:8099/?idc=a%26b&idt=th+1",
                CandidateFicheBean.candidateUrl("http://localhost:8099", "th 1", "a&b"));
        assertEquals("", CandidateFicheBean.candidateUrl("http://localhost:8099", "th1", ""));
    }
}
