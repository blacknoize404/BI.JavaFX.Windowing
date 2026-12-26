package bi.javafx.windowing.geometry;

/** Un rectángulo en píxeles lógicos de pantalla. */
public record Rect(double x, double y, double width, double height) {

    public double right() {
        return x + width;
    }

    public double bottom() {
        return y + height;
    }

    public double centerX() {
        return x + width / 2;
    }

    public double centerY() {
        return y + height / 2;
    }

    public Rect at(double newX, double newY) {
        return new Rect(newX, newY, width, height);
    }

    public Rect shifted(double dx, double dy) {
        return new Rect(x + dx, y + dy, width, height);
    }

    /** Si los tramos [a1, a2] y [b1, b2] se solapan o se tocan (con la tolerancia dada). */
    static boolean overlaps(double a1, double a2, double b1, double b2, double tolerance) {
        return a1 <= b2 + tolerance && b1 <= a2 + tolerance;
    }

    /** Si se solapan o se tocan en vertical (comparten filas). */
    public boolean sharesRows(Rect other, double tolerance) {
        return overlaps(y, bottom(), other.y, other.bottom(), tolerance);
    }

    /** Si se solapan o se tocan en horizontal (comparten columnas). */
    public boolean sharesColumns(Rect other, double tolerance) {
        return overlaps(x, right(), other.x, other.right(), tolerance);
    }

    /** El área en común con otro; cero si no se cruzan. */
    public double intersection(Rect other) {
        double w = Math.min(right(), other.right()) - Math.max(x, other.x);
        double h = Math.min(bottom(), other.bottom()) - Math.max(y, other.y);
        return w > 0 && h > 0 ? w * h : 0;
    }

}
