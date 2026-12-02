package fr.cnrs.opentheso.concept.write.support;

import fr.cnrs.opentheso.entites.Gps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConceptGpsCoordinateParserTest {

    @Test
    void parse_readsGroupedDecimalPairs() {
        List<Gps> points = ConceptGpsCoordinateParser.parse(
                "(48.922548 2.14524) (45.1 5.2)", "TH1", "C1");
        assertEquals(2, points.size());
        assertEquals(48.922548, points.get(0).getLatitude());
        assertEquals(2.14524, points.get(0).getLongitude());
        assertEquals(45.1, points.get(1).getLatitude());
        assertEquals(5.2, points.get(1).getLongitude());
        assertEquals("TH1", points.get(0).getIdTheso());
        assertEquals("C1", points.get(0).getIdConcept());
    }

    @Test
    void parse_acceptsCommaDecimals() {
        List<Gps> points = ConceptGpsCoordinateParser.parse("(45,1 5,2)", "TH1", "C1");
        assertEquals(1, points.size());
        assertEquals(45.1, points.get(0).getLatitude());
        assertEquals(5.2, points.get(0).getLongitude());
    }

    @Test
    void parse_readsCommaSeparatedPairsInOneGroup() {
        List<Gps> points = ConceptGpsCoordinateParser.parse(
                "(48.85 2.35, 48.9 2.4, 49.01 2.51)", "TH1", "C1");
        assertEquals(3, points.size());
        assertEquals(48.85, points.get(0).getLatitude());
        assertEquals(2.35, points.get(0).getLongitude());
        assertEquals(48.9, points.get(1).getLatitude());
        assertEquals(2.4, points.get(1).getLongitude());
        assertEquals(49.01, points.get(2).getLatitude());
        assertEquals(2.51, points.get(2).getLongitude());
        assertEquals(1, points.get(0).getPosition());
        assertEquals(2, points.get(1).getPosition());
        assertEquals(3, points.get(2).getPosition());
    }

    @Test
    void parse_legacyGroupsStayInPartZeroWithoutShape() {
        List<Gps> points = ConceptGpsCoordinateParser.parse("(48.85 2.35, 48.9 2.4)", "TH1", "C1");
        assertEquals(0, points.get(0).getPart());
        assertEquals(null, points.get(1).getShape());
    }

    @Test
    void parse_shapeKeywordsGiveOnePartEach() {
        List<Gps> points = ConceptGpsCoordinateParser.parse(
                "line(48.85 2.35, 48.9 2.4) polygon(45 5, 45.1 5.1, 45 5.2, 45 5) points(43 1)", "TH1", "C1");
        assertEquals(7, points.size());
        assertEquals(List.of(0, 0, 1, 1, 1, 1, 2), points.stream().map(Gps::getPart).toList());
        assertEquals(List.of("line", "line", "polygon", "polygon", "polygon", "polygon", "point"),
                points.stream().map(Gps::getShape).toList());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), points.stream().map(Gps::getPosition).toList());
    }

    @Test
    void parse_blankOrNull_returnsEmpty() {
        assertTrue(ConceptGpsCoordinateParser.parse(null, "TH1", "C1").isEmpty());
        assertTrue(ConceptGpsCoordinateParser.parse("   ", "TH1", "C1").isEmpty());
    }
}
