package bi.javafx.windowing.geometry;

/**
 * Lados de una ventana: los que se apoyan en algo (el borde de la pantalla u otra ventana). De ellos salen las esquinas
 * rectas: una esquina es recta si alguno de sus dos lados está apoyado.
 */
public record Sides(boolean left, boolean top, boolean right, boolean bottom) {

    public static final Sides NONE = new Sides(false, false, false, false);

    public Sides or(Sides other) {
        return new Sides(left || other.left, top || other.top, right || other.right, bottom || other.bottom);
    }

    public boolean any() {
        return left || top || right || bottom;
    }

    /**
     * El radio de cada esquina, en el orden de CSS y de WPF: arriba-izquierda, arriba-derecha, abajo-derecha,
     * abajo-izquierda.
     */
    public double[] corners(double radius) {
        return new double[]{
                left || top ? 0 : radius,
                right || top ? 0 : radius,
                right || bottom ? 0 : radius,
                left || bottom ? 0 : radius};
    }

    /**
     * Como {@link #corners(double)}, para los bordes de la pantalla, y además rectas las esquinas que tapa una vecina
     * ({@link Groups#coveredCorners}).
     */
    public double[] corners(double radius, boolean[] covered) {

        double[] radii = corners(radius);
        for (int i = 0; i < radii.length && i < covered.length; i++) {
            if (covered[i]) {
                radii[i] = 0;
            }
        }
        return radii;

    }

}
