package bi.javafx.windowing.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoublePredicate;

/**
 * Pega los lados que se mueven al cambiar el tamaño de una ventana: al borde del área de trabajo (con el margen) o al
 * de otra ventana que esté a {@code engage} o menos, sin bajar del tamaño mínimo. Igual que {@code BI.Windowing.Resizing}
 * de .NET (caso C22 y C23 de la especificación común).
 */
public final class Resizing {

    private Resizing() {
    }

    /**
     * @param moving los lados que se están arrastrando
     * @param others las demás ventanas
     */
    public static Rect snap(Rect window, Sides moving, Rect area, List<Rect> others, double margin, double engage,
                            double minWidth, double minHeight) {

        List<Double> xs = new ArrayList<>();
        List<Double> ys = new ArrayList<>();
        for (Rect other : others) {
            if (window.sharesRows(other, Groups.TOUCH) || window.sharesColumns(other, Groups.TOUCH)) {
                xs.add(other.x());
                xs.add(other.right());
                ys.add(other.y());
                ys.add(other.bottom());
            }
        }
        double left = window.x();
        double right = window.right();
        double top = window.y();
        double bottom = window.bottom();
        if (moving.left()) {
            double fixed = right;
            left = nearest(left, xs, area.x() + margin, engage, value -> fixed - value >= minWidth);
        }
        if (moving.right()) {
            double fixed = left;
            right = nearest(right, xs, area.right() - margin, engage, value -> value - fixed >= minWidth);
        }
        if (moving.top()) {
            double fixed = bottom;
            top = nearest(top, ys, area.y() + margin, engage, value -> fixed - value >= minHeight);
        }
        if (moving.bottom()) {
            double fixed = top;
            bottom = nearest(bottom, ys, area.bottom() - margin, engage, value -> value - fixed >= minHeight);
        }
        return new Rect(left, top, right - left, bottom - top);

    }

    public static Rect snap(Rect window, Sides moving, Rect area, List<Rect> others) {
        return snap(window, moving, area, others, 0, Magnet.DEFAULT_ENGAGE, 1, 1);
    }

    /** El valor más cercano a {@code free}, a {@code engage} o menos, que respete el mínimo; el borde de la pantalla cuenta primero. */
    private static double nearest(double free, List<Double> values, double screen, double engage, DoublePredicate fits) {

        double best = free;
        double distance = Double.POSITIVE_INFINITY;
        List<Double> all = new ArrayList<>();
        all.add(screen);
        all.addAll(values);
        for (double value : all) {
            double gap = Math.abs(value - free);
            if (gap <= engage && fits.test(value) && gap < distance) {
                best = value;
                distance = gap;
            }
        }
        return best;

    }

}
