package fr.cnrs.opentheso.concept.write.persistence;

import fr.cnrs.opentheso.entites.Gps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConceptMediaWritePersistenceGpsTextTest {

    @Test
    void gpsText_listsPointsInOrderAndSkipsIncompleteOnes() {
        var points = List.of(
                Gps.builder().latitude(43.3).longitude(5.4).position(1).build(),
                Gps.builder().latitude(null).longitude(2.0).position(2).build(),
                Gps.builder().latitude(48.85).longitude(2.35).position(3).build());

        assertEquals("43.3, 5.4 ; 48.85, 2.35", ConceptMediaWritePersistence.gpsText(points));
        assertEquals("", ConceptMediaWritePersistence.gpsText(null));
    }
}
