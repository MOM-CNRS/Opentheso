package fr.cnrs.opentheso.shared.geo;

import fr.cnrs.opentheso.models.skosapi.SKOSGPSCoordinates;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WktGpsTest {

    private static SKOSGPSCoordinates ll(String lat, String lon) {
        return new SKOSGPSCoordinates(lat, lon);
    }

    private static SKOSGPSCoordinates ll(String lat, String lon, int part, String shape) {
        return new SKOSGPSCoordinates(lat, lon, part, shape);
    }

    /** « lat lon » de chaque point, sans partie ni forme. */
    private static List<String> coords(List<SKOSGPSCoordinates> points) {
        return points.stream().map(p -> p.getLat() + " " + p.getLon()).toList();
    }

    private static List<String> shapes(List<SKOSGPSCoordinates> points) {
        return points.stream().map(p -> p.getPart() + ":" + p.getShape()).toList();
    }

    @Test
    void toWkt_writesLongitudeFirst() {
        assertEquals("Point(2.348907 48.854929)", WktGps.toWkt(List.of(ll("48.854929", "2.348907"))));
    }

    @Test
    void toWkt_legacyRowsKeepTheirFormerOutput() {
        assertEquals("MultiPoint((2.1 48.1), (2.2 48.2))",
                WktGps.toWkt(List.of(ll("48.1", "2.1"), ll("48.2", "2.2"))));
        assertEquals("Polygon((2.29 48.85, 2.3 48.86, 2.31 48.85, 2.29 48.85))",
                WktGps.toWkt(List.of(ll("48.85", "2.29"), ll("48.86", "2.3"), ll("48.85", "2.31"), ll("48.85", "2.29"))));
        assertNull(WktGps.toWkt(List.of()));
    }

    @Test
    void toWkt_writesLinesAndMultiGeometries() {
        assertEquals("LineString(2.1 48.1, 2.2 48.2)",
                WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "line"), ll("48.2", "2.2", 0, "line"))));
        assertEquals("MultiLineString((2.1 48.1, 2.2 48.2), (3.1 49.1, 3.2 49.2))",
                WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "line"), ll("48.2", "2.2", 0, "line"),
                        ll("49.1", "3.1", 1, "line"), ll("49.2", "3.2", 1, "line"))));
        assertEquals("MultiPolygon(((2 48, 2.1 48.1, 2.2 48, 2 48)), ((3 49, 3.1 49.1, 3.2 49, 3 49)))",
                WktGps.toWkt(List.of(ll("48", "2", 0, "polygon"), ll("48.1", "2.1", 0, "polygon"), ll("48", "2.2", 0, "polygon"),
                        ll("49", "3", 1, "polygon"), ll("49.1", "3.1", 1, "polygon"), ll("49", "3.2", 1, "polygon"))));
        // Points séparés de plusieurs parties : un seul MultiPoint
        assertEquals("MultiPoint((2.1 48.1), (3.1 49.1))",
                WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "point"), ll("49.1", "3.1", 1, "point"))));
    }

    @Test
    void toWkt_mixedShapesGiveAGeometryCollection() {
        assertEquals("GeometryCollection(Point(2.1 48.1), LineString(3.1 49.1, 3.2 49.2))",
                WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "point"),
                        ll("49.1", "3.1", 1, "line"), ll("49.2", "3.2", 1, "line"))));
    }

    @Test
    void toWkt_downgradesImpossibleShapes() {
        // Ligne d'un seul point, polygone de deux points
        assertEquals("Point(2.1 48.1)", WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "line"))));
        assertEquals("LineString(2.1 48.1, 2.2 48.2)",
                WktGps.toWkt(List.of(ll("48.1", "2.1", 0, "polygon"), ll("48.2", "2.2", 0, "polygon"))));
    }

    @Test
    void parse_readsStandardOrder() {
        assertEquals(List.of("48.854929 2.348907"), coords(WktGps.parse("Point(2.348907 48.854929)")));
        assertEquals(List.of("48.1 2.1", "48.2 2.2"), coords(WktGps.parse("MULTIPOINT((2.1 48.1), (2.2 48.2))")));
        assertEquals(List.of("48.1 2.1", "48.2 2.2"), coords(WktGps.parse("MultiPoint(2.1 48.1, 2.2 48.2)")));
        assertEquals(4, WktGps.parse("POLYGON((2.29 48.85, 2.30 48.86, 2.31 48.85, 2.29 48.85))").size());
    }

    @Test
    void parse_readsPartsAndShapes() {
        assertEquals(List.of("0:line", "0:line", "1:line", "1:line"),
                shapes(WktGps.parse("MULTILINESTRING((2.1 48.1, 2.2 48.2), (3.1 49.1, 3.2 49.2))")));
        assertEquals(List.of("0:polygon", "0:polygon", "0:polygon", "0:polygon",
                        "1:polygon", "1:polygon", "1:polygon", "1:polygon"),
                shapes(WktGps.parse("MULTIPOLYGON(((2 48, 2.1 48.1, 2.2 48, 2 48)), ((3 49, 3.1 49.1, 3.2 49, 3 49)))")));
        assertEquals(List.of("0:point", "1:line", "1:line"),
                shapes(WktGps.parse("GEOMETRYCOLLECTION(POINT(2.1 48.1), LINESTRING(3.1 49.1, 3.2 49.2))")));
        // Trou du polygone ignoré : seul le contour extérieur est gardé
        assertEquals(4, WktGps.parse("POLYGON((0 0, 0 10, 10 10, 0 0), (1 1, 1 2, 2 2, 1 1))").size());
    }

    @Test
    void parse_readsLatitudeFirstForEpsg4326() {
        assertEquals(List.of("48.854929 2.348907"),
                coords(WktGps.parse("<http://www.opengis.net/def/crs/EPSG/0/4326> Point(48.854929 2.348907)")));
    }

    @Test
    void parse_detectsOldLatitudeFirstExportsWhenUnambiguous() {
        // Second value 151.2 cannot be a latitude: this is an old OpenTheso export (lat lon)
        assertEquals(List.of("-33.86 151.2"), coords(WktGps.parse("Point(-33.86 151.2)")));
        // The old malformed MultiPoint((a b, c d)) is still read
        assertEquals(2, WktGps.parse("MultiPoint((-33.8 151.2, -33.9 151.3))").size());
    }

    @Test
    void roundTripKeepsCoordinatesPartsAndShapes() {
        List<SKOSGPSCoordinates> polygon = List.of(ll("48.85", "2.29"), ll("48.86", "2.3"), ll("48.85", "2.31"), ll("48.85", "2.29"));
        assertEquals(coords(polygon), coords(WktGps.parse(WktGps.toWkt(polygon))));
        List<SKOSGPSCoordinates> mixed = List.of(ll("48.1", "2.1", 0, "line"), ll("48.2", "2.2", 0, "line"),
                ll("49.1", "3.1", 1, "point"));
        List<SKOSGPSCoordinates> back = WktGps.parse(WktGps.toWkt(mixed));
        assertEquals(coords(mixed), coords(back));
        assertEquals(shapes(mixed), shapes(back));
    }

    @Test
    void parse_ignoresUnknownText() {
        assertTrue(WktGps.parse("n'importe quoi").isEmpty());
        assertTrue(WktGps.parse("POINT(2 48").isEmpty());
        assertTrue(WktGps.parse(null).isEmpty());
    }
}
