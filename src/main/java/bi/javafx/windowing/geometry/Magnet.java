package bi.javafx.windowing.geometry;

import java.util.ArrayList;
import java.util.List;

/**
 * El imán de una ventana mientras se arrastra: la pega a los bordes del área de trabajo y a los de otras ventanas, y la
 * alinea con la vecina a la que se pega. Cada eje se resuelve por separado.
 * <p>
 * <b>Histéresis:</b> se engancha a {@link #engage()} píxeles y no se suelta hasta pasar de {@link #release()}; con un
 * solo umbral, un píxel de ratón bastaba para que la ventana saltara sin parar. <b>Deslizamiento:</b> engancharse o
 * soltarse no la hace saltar, lo que saltaría se convierte en un desfase que se apaga con {@link #advance(double)}.
 * Mientras no cambia lo que la retiene, sigue al ratón sin retraso.
 * <p>
 * Es la misma lógica que {@code BI.Windowing.Magnet} de .NET; los casos comunes están en
 * {@code Source/_Compartido/ventanas-que-se-pegan.md}.
 */
public final class Magnet {

    public static final double DEFAULT_ENGAGE = 20;
    public static final double DEFAULT_RELEASE = 32;
    /** En este tiempo se recorre el 63 % del deslizamiento; el resto, en unas tres veces más. */
    public static final double GLIDE_SECONDS = 0.045;
    /** Por debajo de medio píxel el desfase ya no se ve: se da por terminado. */
    private static final double DONE = 0.5;
    /** Lo que se tolera al reconocer una ventana que ya estaba apoyada en un borde. */
    private static final double ADOPT_TOLERANCE = 2;

    /** Otra ventana a la que se puede pegar, con un nombre que la identifique mientras dure el arrastre. */
    public record Neighbor(String id, Rect rect) {
    }

    private record Candidate(String key, double value) {
    }

    private double engage = DEFAULT_ENGAGE;
    private double release = DEFAULT_RELEASE;
    private double margin;
    private Rect target = new Rect(0, 0, 0, 0);
    private double offsetX;
    private double offsetY;
    private String heldX;
    private String heldY;

    public double engage() {
        return engage;
    }

    public Magnet engage(double value) {
        engage = Math.max(0, value);
        return this;
    }

    /** Nunca menor que la distancia de enganche. */
    public double release() {
        return Math.max(release, engage);
    }

    public Magnet release(double value) {
        release = value;
        return this;
    }

    /** Separación con el borde de la pantalla al pegarse (no con otras ventanas). */
    public double margin() {
        return margin;
    }

    public Magnet margin(double value) {
        margin = Math.max(0, value);
        return this;
    }

    /** Dónde queda la ventana al terminar el deslizamiento. */
    public Rect target() {
        return target;
    }

    /** Dónde se dibuja ahora. */
    public Rect current() {
        return target.shifted(offsetX, offsetY);
    }

    public boolean isGliding() {
        return offsetX != 0 || offsetY != 0;
    }

    /** Los bordes de la pantalla a los que está pegada ahora. */
    public Sides heldScreenEdges() {
        return new Sides("screen|left".equals(heldX), "screen|top".equals(heldY),
                "screen|right".equals(heldX), "screen|bottom".equals(heldY));
    }

    /** Si algo la retiene en ese eje (un borde de la pantalla, otra ventana o la alineación con ella). */
    public boolean isHeldX() {
        return heldX != null;
    }

    public boolean isHeldY() {
        return heldY != null;
    }

    /**
     * Toma la posición de una ventana que no se está arrastrando, sin deslizamiento. Si ya estaba apoyada en un borde
     * del área (o a {@link #margin()} de él), la da por pegada a ese borde.
     */
    public void adopt(Rect window, Rect area) {

        target = window;
        offsetX = 0;
        offsetY = 0;
        heldX = rests(window.x() - area.x()) ? "screen|left" : rests(area.right() - window.right()) ? "screen|right" : null;
        heldY = rests(window.y() - area.y()) ? "screen|top" : rests(area.bottom() - window.bottom()) ? "screen|bottom" : null;

    }

    private boolean rests(double gap) {
        return Math.abs(gap) <= ADOPT_TOLERANCE || Math.abs(gap - margin) <= ADOPT_TOLERANCE;
    }

    /** Quita el desfase: la ventana salta a su destino (movimiento reducido). */
    public Rect skipGlide() {

        offsetX = 0;
        offsetY = 0;
        return target;

    }

    /**
     * Coloca la ventana durante el arrastre.
     *
     * @param free      donde la dejaría el ratón si no hubiera imán
     * @param neighbors las demás ventanas a las que se puede pegar (no las de su propio grupo)
     * @param area      el área de trabajo de la pantalla en la que está
     * @return dónde se dibuja en este momento (con el desfase del deslizamiento)
     */
    public Rect drag(Rect free, List<Neighbor> neighbors, Rect area) {

        // Primera pasada: los bordes de la pantalla y los de las vecinas, lado con lado
        List<Candidate> xs = new ArrayList<>();
        List<Candidate> ys = new ArrayList<>();
        xs.add(new Candidate("screen|left", area.x() + margin));
        xs.add(new Candidate("screen|right", area.right() - margin - free.width()));
        ys.add(new Candidate("screen|top", area.y() + margin));
        ys.add(new Candidate("screen|bottom", area.bottom() - margin - free.height()));
        for (Neighbor neighbor : neighbors) {
            Rect other = neighbor.rect();
            if (free.sharesRows(other, Groups.TOUCH)) {
                xs.add(new Candidate(neighbor.id() + "|right-of", other.right()));
                xs.add(new Candidate(neighbor.id() + "|left-of", other.x() - free.width()));
            }
            if (free.sharesColumns(other, Groups.TOUCH)) {
                ys.add(new Candidate(neighbor.id() + "|below", other.bottom()));
                ys.add(new Candidate(neighbor.id() + "|above", other.y() - free.height()));
            }
        }
        Candidate x = resolve(free.x(), xs, heldX);
        Candidate y = resolve(free.y(), ys, heldY);

        // Segunda pasada: pegada lado con lado a una vecina, se alinea con ella en el otro eje
        if (y == null && x != null && !x.key().startsWith("screen|")) {
            Rect other = find(neighbors, owner(x.key()));
            if (other != null) {
                y = resolve(free.y(), List.of(
                        new Candidate(owner(x.key()) + "|align-top", other.y()),
                        new Candidate(owner(x.key()) + "|align-bottom", other.bottom() - free.height())), heldY);
            }
        }
        if (x == null && y != null && !y.key().startsWith("screen|")) {
            Rect other = find(neighbors, owner(y.key()));
            if (other != null) {
                x = resolve(free.x(), List.of(
                        new Candidate(owner(y.key()) + "|align-left", other.x()),
                        new Candidate(owner(y.key()) + "|align-right", other.right() - free.width())), heldX);
            }
        }

        Rect next = free.at(x == null ? free.x() : x.value(), y == null ? free.y() : y.value());
        String nextX = x == null ? null : x.key();
        String nextY = y == null ? null : y.key();
        // Lo que saltaría al engancharse o soltarse pasa a ser deslizamiento
        if (!java.util.Objects.equals(nextX, heldX)) {
            offsetX += target.x() - next.x();
        }
        if (!java.util.Objects.equals(nextY, heldY)) {
            offsetY += target.y() - next.y();
        }
        target = next;
        heldX = nextX;
        heldY = nextY;
        return current();

    }

    /**
     * Vuelve a apoyarla en los bordes de la pantalla que la retenían cuando cambian su tamaño, el área de trabajo o el
     * margen (casos C25 y C26). Con {@code glide}, se desliza desde donde estaba.
     */
    public Rect settle(Rect window, Rect area, boolean glide) {

        Sides held = heldScreenEdges();
        double x = held.left() ? area.x() + margin : held.right() ? area.right() - margin - window.width() : window.x();
        double y = held.top() ? area.y() + margin : held.bottom() ? area.bottom() - margin - window.height() : window.y();
        return glideTo(window, window.at(x, y), glide);

    }

    /** La lleva de un sitio a otro, deslizándose si {@code glide}, sin cambiar lo que la retiene. */
    public Rect glideTo(Rect from, Rect to, boolean glide) {

        offsetX = glide ? from.x() - to.x() : 0;
        offsetY = glide ? from.y() - to.y() : 0;
        target = to;
        return current();

    }

    /** Avanza el deslizamiento. Devuelve dónde se dibuja en este fotograma. */
    public Rect advance(double seconds) {

        double left = Math.exp(-Math.max(0, seconds) / GLIDE_SECONDS);
        offsetX = fade(offsetX * left);
        offsetY = fade(offsetY * left);
        return current();

    }

    private static double fade(double offset) {
        return Math.abs(offset) < DONE ? 0 : offset;
    }

    /** Lo que la retiene: lo que ya la retenía si no se ha alejado más de {@code release}; si no, lo más cercano. */
    private Candidate resolve(double free, List<Candidate> candidates, String held) {

        if (held != null) {
            for (Candidate candidate : candidates) {
                if (candidate.key().equals(held) && Math.abs(free - candidate.value()) <= release()) {
                    return candidate;
                }
            }
        }
        Candidate best = null;
        double distance = engage;
        for (Candidate candidate : candidates) {
            double gap = Math.abs(free - candidate.value());
            if (gap <= distance && (best == null || gap < Math.abs(free - best.value()))) {
                best = candidate;
                distance = gap;
            }
        }
        return best;

    }

    private static String owner(String key) {
        return key.substring(0, key.lastIndexOf('|'));
    }

    private static Rect find(List<Neighbor> neighbors, String id) {

        for (Neighbor neighbor : neighbors) {
            if (neighbor.id().equals(id)) {
                return neighbor.rect();
            }
        }
        return null;

    }

}
