package bi.javafx.windowing.geometry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ventanas unidas: las que se tocan lado con lado forman un grupo que se mueve junto, y los lados unidos pierden sus
 * esquinas redondas. Solo geometría.
 */
public final class Groups {

    /** Dos bordes a esta distancia o menos están juntos (los redondeos de la escala de pantalla dejan medio píxel). */
    public static final double TOUCH = 1.5;

    private Groups() {
    }

    /**
     * Si están lado con lado, una a la izquierda de la otra, y comparten un tramo de filas: tocarse solo por una
     * esquina no las une.
     */
    static boolean touchHorizontally(Rect a, Rect b) {
        return Math.min(a.bottom(), b.bottom()) - Math.max(a.y(), b.y()) > TOUCH
                && (Math.abs(a.right() - b.x()) <= TOUCH || Math.abs(b.right() - a.x()) <= TOUCH);
    }

    /** Si están una encima de la otra y comparten un tramo de columnas. */
    static boolean touchVertically(Rect a, Rect b) {
        return Math.min(a.right(), b.right()) - Math.max(a.x(), b.x()) > TOUCH
                && (Math.abs(a.bottom() - b.y()) <= TOUCH || Math.abs(b.bottom() - a.y()) <= TOUCH);
    }

    public static boolean joined(Rect a, Rect b) {
        return touchHorizontally(a, b) || touchVertically(a, b);
    }

    /** El grupo de la ventana {@code start}: las unidas a ella directa o indirectamente, ella incluida. */
    public static Set<Integer> of(int start, List<Rect> all) {

        Set<Integer> found = new LinkedHashSet<>();
        Deque<Integer> pending = new ArrayDeque<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            int current = pending.poll();
            if (!found.add(current)) {
                continue;
            }
            for (int i = 0; i < all.size(); i++) {
                if (!found.contains(i) && joined(all.get(current), all.get(i))) {
                    pending.add(i);
                }
            }
        }
        return found;

    }

    /**
     * Los lados de la ventana {@code index} unidos a otra. Hace falta compartir algo más que una esquina: dos ventanas
     * que solo se tocan en un punto no unen ningún lado.
     */
    public static Sides joinedSides(int index, List<Rect> all) {

        Rect self = all.get(index);
        boolean left = false;
        boolean top = false;
        boolean right = false;
        boolean bottom = false;
        for (int i = 0; i < all.size(); i++) {
            if (i == index) {
                continue;
            }
            Rect other = all.get(i);
            boolean rows = Math.min(self.bottom(), other.bottom()) - Math.max(self.y(), other.y()) > TOUCH;
            boolean columns = Math.min(self.right(), other.right()) - Math.max(self.x(), other.x()) > TOUCH;
            left |= rows && Math.abs(other.right() - self.x()) <= TOUCH;
            right |= rows && Math.abs(self.right() - other.x()) <= TOUCH;
            top |= columns && Math.abs(other.bottom() - self.y()) <= TOUCH;
            bottom |= columns && Math.abs(self.bottom() - other.y()) <= TOUCH;
        }
        return new Sides(left, top, right, bottom);

    }

    /**
     * Qué esquinas de la ventana {@code index} quedan tapadas por una vecina unida, en el orden de CSS y de WPF:
     * arriba-izquierda, arriba-derecha, abajo-derecha, abajo-izquierda. Una esquina solo se vuelve recta si la vecina la
     * cubre: con ventanas escalonadas, la esquina que queda al aire sigue redonda aunque su lado esté unido en parte
     * (caso C27).
     */
    public static boolean[] coveredCorners(int index, List<Rect> all) {

        Rect self = all.get(index);
        boolean[] covered = new boolean[4];
        for (int i = 0; i < all.size(); i++) {
            if (i == index) {
                continue;
            }
            Rect other = all.get(i);
            boolean rows = Math.min(self.bottom(), other.bottom()) - Math.max(self.y(), other.y()) > TOUCH;
            boolean columns = Math.min(self.right(), other.right()) - Math.max(self.x(), other.x()) > TOUCH;
            boolean reachesTop = other.y() <= self.y() + TOUCH;
            boolean reachesBottom = other.bottom() >= self.bottom() - TOUCH;
            boolean reachesLeft = other.x() <= self.x() + TOUCH;
            boolean reachesRight = other.right() >= self.right() - TOUCH;
            if (rows && Math.abs(other.right() - self.x()) <= TOUCH) {
                covered[0] |= reachesTop;
                covered[3] |= reachesBottom;
            }
            if (rows && Math.abs(self.right() - other.x()) <= TOUCH) {
                covered[1] |= reachesTop;
                covered[2] |= reachesBottom;
            }
            if (columns && Math.abs(other.bottom() - self.y()) <= TOUCH) {
                covered[0] |= reachesLeft;
                covered[1] |= reachesRight;
            }
            if (columns && Math.abs(self.bottom() - other.y()) <= TOUCH) {
                covered[3] |= reachesLeft;
                covered[2] |= reachesRight;
            }
        }
        return covered;

    }

    /**
     * Los lados de la ventana {@code index} tapados enteros por vecinas unidas (entre una o varias). De ellos, el de la
     * izquierda y el de arriba se quedan sin borde: la línea la pone la vecina. Un lado tapado solo en parte conserva
     * su borde, porque el resto del lado queda al aire.
     */
    public static Sides fullyJoinedSides(int index, List<Rect> all) {

        Rect self = all.get(index);
        List<double[]> left = new java.util.ArrayList<>();
        List<double[]> right = new java.util.ArrayList<>();
        List<double[]> top = new java.util.ArrayList<>();
        List<double[]> bottom = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (i == index) {
                continue;
            }
            Rect other = all.get(i);
            if (Math.abs(other.right() - self.x()) <= TOUCH) {
                left.add(new double[]{other.y(), other.bottom()});
            }
            if (Math.abs(self.right() - other.x()) <= TOUCH) {
                right.add(new double[]{other.y(), other.bottom()});
            }
            if (Math.abs(other.bottom() - self.y()) <= TOUCH) {
                top.add(new double[]{other.x(), other.right()});
            }
            if (Math.abs(self.bottom() - other.y()) <= TOUCH) {
                bottom.add(new double[]{other.x(), other.right()});
            }
        }
        return new Sides(covers(left, self.y(), self.bottom()), covers(top, self.x(), self.right()),
                covers(right, self.y(), self.bottom()), covers(bottom, self.x(), self.right()));

    }

    /** Si los tramos juntos cubren [from, to] sin huecos (con la tolerancia de {@link #TOUCH}). */
    private static boolean covers(List<double[]> spans, double from, double to) {

        spans.sort(java.util.Comparator.comparingDouble(span -> span[0]));
        double reached = from;
        for (double[] span : spans) {
            if (span[0] > reached + TOUCH) {
                break;
            }
            reached = Math.max(reached, span[1]);
        }
        return !spans.isEmpty() && reached >= to - TOUCH;

    }

    /** Los bordes del área de trabajo que la ventana toca. */
    public static Sides touchingArea(Rect window, Rect area, double tolerance) {
        return new Sides(
                Math.abs(window.x() - area.x()) <= tolerance,
                Math.abs(window.y() - area.y()) <= tolerance,
                Math.abs(window.right() - area.right()) <= tolerance,
                Math.abs(window.bottom() - area.bottom()) <= tolerance);
    }

    /** Mueve un grupo: los rectángulos de {@code members} desplazados lo mismo. */
    public static List<Rect> shift(List<Rect> all, Set<Integer> members, double dx, double dy) {

        List<Rect> moved = new ArrayList<>(all);
        for (int index : members) {
            moved.set(index, all.get(index).shifted(dx, dy));
        }
        return moved;

    }

    /** Hacia dónde se aparta una ventana para separarla de su grupo: 32 px en diagonal, hacia donde quepa. */
    public static Rect detached(Rect window, Rect area) {

        double step = 32;
        double dx = window.right() + step <= area.right() ? step : -step;
        double dy = window.bottom() + step <= area.bottom() ? step : -step;
        return window.shifted(dx, dy);

    }

}
