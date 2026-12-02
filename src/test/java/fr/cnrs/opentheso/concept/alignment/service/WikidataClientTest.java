package fr.cnrs.opentheso.concept.alignment.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WikidataClientTest {

    @Test
    void entityId_acceptsUsualWikidataUris() {
        assertEquals("Q42", WikidataClient.entityId("http://www.wikidata.org/entity/Q42").orElseThrow());
        assertEquals("Q42", WikidataClient.entityId("https://www.wikidata.org/wiki/Q42").orElseThrow());
        assertEquals("Q42", WikidataClient.entityId("https://www.wikidata.org/wiki/Special:EntityData/Q42.json").orElseThrow());
        assertTrue(WikidataClient.entityId("https://vocabs.example.org/Q42").isEmpty());
        assertTrue(WikidataClient.entityId("https://www.wikidata.org/wiki/Property:P18").isEmpty());
    }

    @Test
    void normalizeFileName_matchesStoredAndRemoteForms() {
        assertEquals(WikidataClient.normalizeFileName("Amphorae stacking.jpg"),
                WikidataClient.normalizeFileName(WikidataClient.COMMONS_FILE_PATH + "Amphorae_stacking.jpg"));
        assertEquals(WikidataClient.normalizeFileName("Fourvière vue.jpg"),
                WikidataClient.normalizeFileName(WikidataClient.COMMONS_FILE_PATH + "Fourvi%C3%A8re_vue.jpg"));
    }

    @Test
    void gpsTextProducedForWikidata_isAcceptedByConceptParser() {
        var parsed = fr.cnrs.opentheso.concept.write.support.ConceptGpsCoordinateParser
                .parse("points(45.7675 4.835)", "TH1", "C1");
        assertEquals(1, parsed.size());
        assertEquals(45.7675, parsed.get(0).getLatitude(), 1e-9);
        assertEquals(4.835, parsed.get(0).getLongitude(), 1e-9);
    }
}
