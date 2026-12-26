package bi.javafx.windowing.geometry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shared cases of {@code Source/_Compartido/ventanas-que-se-pegan.md}. The .NET module tests the same cases under
 * the same numbers: if one changes here, it changes there.
 */
class SharedCasesTest {

    private static final Rect AREA = new Rect(0, 0, 1920, 1040);
    private static final Rect A = new Rect(500, 300, 220, 100);
    private static final double W = 220;
    private static final double H = 100;

    private static Rect at(double x, double y) {
        return new Rect(x, y, W, H);
    }

    private static List<Magnet.Neighbor> withA() {
        return List.of(new Magnet.Neighbor("A", A));
    }

    /** A magnet that starts where the window is, free, and places it without gliding. */
    private static Magnet magnetAt(Rect start) {
        Magnet magnet = new Magnet();
        magnet.adopt(start, AREA);
        return magnet;
    }

    private static Rect place(Magnet magnet, Rect free, List<Magnet.Neighbor> neighbors) {
        magnet.drag(free, neighbors, AREA);
        return magnet.target();
    }

    @Test
    void c01_alone_snapsToTheLeftEdge() {
        Magnet magnet = magnetAt(at(400, 300));
        assertEquals(at(0, 300), place(magnet, at(12, 300), List.of()));
        assertEquals(new Sides(true, false, false, false), magnet.heldScreenEdges());
    }

    @Test
    void c02_heldLeft_staysUntilPastTheReleaseDistance() {
        Magnet magnet = magnetAt(at(400, 300));
        place(magnet, at(12, 300), List.of());
        assertEquals(0, place(magnet, at(25, 300), List.of()).x());
        assertEquals(33, place(magnet, at(33, 300), List.of()).x());
    }

    @Test
    void c03_onePixelBackAndForth_doesNotToggle() {
        Magnet magnet = magnetAt(at(400, 300));
        for (int i = 0; i < 10; i++) {
            assertEquals(0, place(magnet, at(20, 300), List.of()).x());
            assertEquals(0, place(magnet, at(21, 300), List.of()).x());
        }
    }

    @Test
    void c04_screenCorner_holdsTwoEdges() {
        Magnet magnet = magnetAt(at(400, 300));
        assertEquals(at(0, 0), place(magnet, at(10, 9), List.of()));
        assertEquals(new Sides(true, true, false, false), magnet.heldScreenEdges());
    }

    @Test
    void c05_margin_isKeptFromTheScreenEdge() {
        Magnet magnet = magnetAt(at(400, 300)).margin(8);
        assertEquals(8, place(magnet, at(15, 300), List.of()).x());
    }

    @Test
    void c06_besideAnother_sticksToItsRightAndLinesUpTheTop() {
        assertEquals(at(720, 300), place(magnetAt(at(900, 500)), at(729, 309), withA()));
    }

    @Test
    void c07_belowAnother_sticksUnderItAndLinesUpTheLeft() {
        assertEquals(at(500, 400), place(magnetAt(at(900, 500)), at(493, 410), withA()));
    }

    @Test
    void c08_withoutSharedRows_nothingAttracts() {
        assertEquals(at(725, 600), place(magnetAt(at(900, 500)), at(725, 600), withA()));
    }

    @Test
    void c09_stuckToAnother_staysUntilPastTheReleaseDistance() {
        Magnet magnet = magnetAt(at(900, 500));
        place(magnet, at(729, 309), withA());
        assertEquals(720, place(magnet, at(750, 300), withA()).x());
        assertEquals(753, place(magnet, at(753, 300), withA()).x());
    }

    private static final List<Rect> GROUP = List.of(A, at(720, 300), at(720, 400), at(1500, 800));

    @Test
    void c10_joinedWindowsFormAGroup() {
        assertEquals(Set.of(0, 1, 2), Groups.of(2, GROUP));
        assertEquals(Set.of(3), Groups.of(3, GROUP));
    }

    @Test
    void c11_theGroupMovesAsOne() {
        List<Rect> moved = Groups.shift(GROUP, Groups.of(2, GROUP), 10, -5);
        assertEquals(A.shifted(10, -5), moved.get(0));
        assertEquals(at(730, 295), moved.get(1));
        assertEquals(at(730, 395), moved.get(2));
        assertEquals(GROUP.get(3), moved.get(3));
    }

    @Test
    void c12_withAlt_onlyThatWindowMoves() {
        List<Rect> moved = Groups.shift(GROUP, Set.of(2), 10, -5);
        assertEquals(at(730, 395), moved.get(2));
        assertEquals(GROUP.get(0), moved.get(0));
        assertEquals(GROUP.get(1), moved.get(1));
    }

    @Test
    void c13_joinedSides() {
        List<Rect> all = List.of(A, at(720, 300), at(500, 400));
        assertEquals(new Sides(false, false, true, true), Groups.joinedSides(0, all));
        assertEquals(new Sides(true, false, false, false), Groups.joinedSides(1, all));
        assertEquals(new Sides(false, true, false, false), Groups.joinedSides(2, all));
    }

    @Test
    void c14_touchingOnlyAtACorner_joinsNoSide() {
        List<Rect> all = List.of(at(720, 300), at(500, 400));
        assertEquals(Sides.NONE, Groups.joinedSides(0, all));
        assertEquals(Sides.NONE, Groups.joinedSides(1, all));
        assertFalse(Groups.joined(all.get(0), all.get(1)));
    }

    @Test
    void c15_cornersOfAWindowJoinedRightAndBelow() {
        assertArrayEquals(new double[]{10, 0, 0, 0}, new Sides(false, false, true, true).corners(10));
    }

    @Test
    void c16_cornersOfAWindowInTheBottomLeftOfTheScreen() {
        Sides touching = Groups.touchingArea(new Rect(0, 840, 300, 200), AREA, 1);
        assertEquals(new Sides(true, false, false, true), touching);
        assertArrayEquals(new double[]{0, 10, 0, 0}, touching.corners(10));
    }

    @Test
    void c17_engaging_glidesInsteadOfJumping() {
        Magnet magnet = magnetAt(at(15, 300));
        assertEquals(15, magnet.drag(at(15, 300), List.of(), AREA).x(), 1e-9);
        assertEquals(15 * Math.exp(-1), magnet.advance(Magnet.GLIDE_SECONDS).x(), 1e-6);
        magnet.advance(0.2 - Magnet.GLIDE_SECONDS);
        assertEquals(0, magnet.current().x());
        assertFalse(magnet.isGliding());
    }

    @Test
    void c18_freeDrag_followsTheMouseWithoutDelay() {
        Magnet magnet = magnetAt(at(400, 500));
        for (int x = 400; x <= 600; x += 25) {
            assertEquals(x, magnet.drag(at(x, 500), List.of(), AREA).x());
            assertFalse(magnet.isGliding());
        }
    }

    @Test
    void c19_placesRoundTrip_skippingWhatCannotBeRead() {
        Map<String, double[]> places = Places.parse("a@10,20; b ;c@oops;;d@1.6,2");
        assertArrayEquals(new double[]{10, 20}, places.get("a"));
        assertFalse(Places.hasPlace(places.get("b")));
        assertFalse(Places.hasPlace(places.get("c")));
        assertArrayEquals(new double[]{1.6, 2}, places.get("d"));
        assertEquals("a@10,20;b;c;d@2,2", Places.format(places));
    }

    @Test
    void c20_aPlaceOffEveryScreen_fallsBackToTheDefault() {
        assertFalse(Places.isVisible(at(3000, 200), List.of(AREA)));
        assertTrue(Places.isVisible(at(1800, 200), List.of(AREA)));
        Rect first = Places.fallback(W, H, AREA, 16, List.of());
        assertEquals(at(1920 - W - 16, 1040 - H - 16), first);
        // The next one goes right on top of it, joined
        assertEquals(first.shifted(0, -H), Places.fallback(W, H, AREA, 16, List.of(first)));
    }

    @Test
    void c21_reducedMotion_lands_atOnce() {
        Magnet magnet = magnetAt(at(15, 300));
        magnet.drag(at(15, 300), List.of(), AREA);
        assertEquals(0, magnet.skipGlide().x());
        assertFalse(magnet.isGliding());
    }

}
