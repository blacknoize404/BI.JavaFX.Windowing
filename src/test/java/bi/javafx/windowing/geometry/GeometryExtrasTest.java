package bi.javafx.windowing.geometry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared cases C22 and C23 (resizing) and the edge cases that the .NET module also tests in its {@code GeometryTests},
 * so that both behave the same beyond the numbered cases.
 */
class GeometryExtrasTest {

    private static final Rect AREA = new Rect(0, 0, 1920, 1040);

    private static Rect at(double x, double y) {
        return new Rect(x, y, 220, 100);
    }

    private static Rect settled(Magnet magnet, Rect free, List<Magnet.Neighbor> neighbors) {
        magnet.drag(free, neighbors, AREA);
        return magnet.advance(1);
    }

    @Test
    void c22_resizing_snapsOnlyTheMovingSides() {
        Rect window = new Rect(1000, 300, 910, 300);
        Sides right = new Sides(false, false, true, false);
        Sides left = new Sides(true, false, false, false);
        assertEquals(new Rect(1000, 300, 920, 300), Resizing.snap(window, right, AREA, List.of()));
        assertEquals(window, Resizing.snap(window, left, AREA, List.of()));
        assertEquals(new Rect(1000, 300, 904, 300),
                Resizing.snap(window, right, AREA, List.of(), 16, Magnet.DEFAULT_ENGAGE, 1, 1));
    }

    @Test
    void c23_resizing_doesNotGoBelowTheMinimum() {
        List<Rect> other = List.of(at(780, 300));
        Sides left = new Sides(true, false, false, false);
        assertEquals(1000, Resizing.snap(new Rect(1015, 300, 285, 100), left, AREA, other, 0, 20, 280, 1).x());
        assertEquals(985, Resizing.snap(new Rect(985, 300, 285, 100), left, AREA, other, 0, 20, 280, 1).x());
    }

    @Test
    void aDraggedWindow_keepsItsAlignment_untilItMovesAwayFromTheNeighbor() {
        List<Magnet.Neighbor> neighbor = List.of(new Magnet.Neighbor("a", at(500, 300)));
        Magnet magnet = new Magnet();
        magnet.adopt(at(1000, 600), AREA);
        magnet.drag(at(725, 310), neighbor, AREA);
        assertEquals(at(720, 300), magnet.target());
        magnet.drag(at(725, 330), neighbor, AREA);
        assertEquals(300, magnet.target().y());
        magnet.drag(at(725, 333), neighbor, AREA);
        assertEquals(at(720, 333), magnet.target());
        magnet.drag(at(780, 310), neighbor, AREA);
        assertEquals(at(780, 310), magnet.target());
    }

    @Test
    void theNearestEdgeWins_whetherScreenOrWindow() {
        List<Magnet.Neighbor> neighbor = List.of(new Magnet.Neighbor("a", new Rect(0, 300, 12, 100)));
        Magnet magnet = new Magnet();
        magnet.adopt(at(1000, 600), AREA);
        assertEquals(12, settled(magnet, at(9, 300), neighbor).x());
        magnet.adopt(at(1000, 600), AREA);
        assertEquals(0, settled(magnet, at(4, 300), neighbor).x());
    }

    @Test
    void margin_doesNotApplyBetweenWindows() {
        Magnet magnet = new Magnet().margin(16);
        magnet.adopt(at(1000, 600), AREA);
        assertEquals(720, settled(magnet, at(728, 300), List.of(new Magnet.Neighbor("a", at(500, 300)))).x());
    }

    @Test
    void glideTo_startsWhereItWas_andEndsAtTheTarget() {
        Magnet magnet = new Magnet();
        assertEquals(at(100, 100), magnet.glideTo(at(100, 100), at(132, 132), true));
        assertEquals(at(132, 132), magnet.advance(1));
    }

    @Test
    void settle_keepsTheRightEdge_whenTheWidthChanges() {
        Magnet magnet = new Magnet();
        magnet.adopt(at(1700, 500), AREA);
        Rect wider = new Rect(1700, 500, 260, 100);
        assertEquals(new Rect(1660, 500, 260, 100), magnet.settle(wider, AREA, false));
    }

    @Test
    void settle_appliesANewMargin() {
        Magnet magnet = new Magnet();
        magnet.adopt(at(0, 300), AREA);
        magnet.margin(16);
        assertEquals(at(16, 300), magnet.settle(at(0, 300), AREA, false));
    }

    @Test
    void detached_goesWhereItFits() {
        assertEquals(at(1032, 532), Groups.detached(at(1000, 500), AREA));
        assertEquals(at(1668, 908), Groups.detached(at(1700, 940), AREA));
    }

    @Test
    void placesWithoutWindows_isEmpty() {
        assertTrue(Places.parse("").isEmpty());
        assertTrue(Places.parse(null).isEmpty());
        assertTrue(Places.parse(" ; ;@3,4;").isEmpty());
    }

    @Test
    void places_readDecimalsWithAPoint_andRoundHalfUp() {
        assertEquals("a@-3,8", Places.format(Places.parse("a@-2.6,7.5")));
    }

    /** The staggered widgets of the user's screenshot: only the corners a neighbour really covers become square. */
    @Test
    void c27_staggeredWindows_onlyCoveredCornersBecomeSquare() {
        Rect cuba = new Rect(20, 180, 352, 138);
        Rect cloudflare = new Rect(202, 42, 352, 138);
        Rect google = new Rect(554, 13, 354, 138);
        List<Rect> all = List.of(cuba, cloudflare, google);
        // Cloudflare: right side joined to Google from its top down to 151, so only its top-right corner is covered;
        // its bottom side is joined to Cuba from 202 to 372, so only its bottom-left corner is covered
        assertArrayEquals(new boolean[]{false, true, false, true}, Groups.coveredCorners(1, all));
        // Google: only the bottom-left corner sits on Cloudflare; the top-left one is in the air above it
        assertArrayEquals(new boolean[]{false, false, false, true}, Groups.coveredCorners(2, all));
        // Cuba: only the top-right corner is under Cloudflare
        assertArrayEquals(new boolean[]{false, true, false, false}, Groups.coveredCorners(0, all));
        assertArrayEquals(new double[]{10, 0, 10, 0}, Sides.NONE.corners(10, Groups.coveredCorners(1, all)));
        // Partly joined sides keep their border: none of them is covered from end to end
        assertEquals(Sides.NONE, Groups.fullyJoinedSides(1, all));
        assertEquals(Sides.NONE, Groups.fullyJoinedSides(2, all));
    }

    @Test
    void aSideCoveredByTwoNeighbours_losesItsBorder() {
        Rect tall = new Rect(720, 300, 220, 200);
        List<Rect> all = List.of(at(500, 300), at(500, 400), tall);
        assertEquals(new Sides(true, false, false, false), Groups.fullyJoinedSides(2, all));
        assertArrayEquals(new boolean[]{true, false, false, true}, Groups.coveredCorners(2, all));
    }

}
