package bi.javafx.windowing;

import bi.javafx.windowing.geometry.Groups;
import bi.javafx.windowing.geometry.Magnet;
import bi.javafx.windowing.geometry.Places;
import bi.javafx.windowing.geometry.Rect;
import bi.javafx.windowing.geometry.Resizing;
import bi.javafx.windowing.geometry.Sides;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.event.EventHandler;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Un conjunto de ventanas que se pegan entre sí y a los bordes de la pantalla, como las de Winamp.
 * <ul>
 *   <li>Al arrastrar una se mueve todo su grupo (las que se tocan lado con lado); con Alt, solo ella.</li>
 *   <li>El imán ({@link Magnet}) la pega a los bordes de otras ventanas y del área de trabajo, con histéresis, y se
 *       desliza hasta ellos en vez de saltar.</li>
 *   <li>Las esquinas apoyadas en el borde de la pantalla o tapadas por otra ventana se vuelven rectas con una
 *       transición corta, y entre dos ventanas unidas queda una sola línea de borde.</li>
 *   <li>Sin animaciones si el sistema pide reducir el movimiento.</li>
 * </ul>
 * La aplicación crea y muestra sus ventanas; aquí se las registra con {@link #add}, se les da sitio con {@link #place}
 * y se guardan sus posiciones con {@link #places()} cuando avisa {@link #setOnPlacesChanged}. Todo en el hilo de
 * JavaFX.
 */
public final class StickyWindows {

    /** Cómo se pintan las esquinas y los bordes de una ventana; por defecto, con estilo en línea en su forma. */
    @FunctionalInterface
    public interface CornerPainter {

        /**
         * @param radii  arriba-izquierda, arriba-derecha, abajo-derecha, abajo-izquierda
         * @param joined los lados tapados enteros por otras ventanas (el de la izquierda y el de arriba se quedan sin
         *               borde: la línea la pone la vecina)
         */
        void paint(Region shape, double[] radii, Sides joined);

        /** Fondo y borde redondeados con estilo en línea; quita el borde izquierdo o de arriba si está unido. */
        CornerPainter INLINE_STYLE = (shape, radii, joined) -> {
            String corners = String.format(Locale.ROOT, "%.1f %.1f %.1f %.1f", radii[0], radii[1], radii[2], radii[3]);
            String borders = (joined.top() ? "0 " : "1 ") + "1 1 " + (joined.left() ? "0" : "1");
            shape.setStyle("-fx-background-radius: " + corners + "; -fx-border-radius: " + corners
                    + "; -fx-border-width: " + borders + ";");
        };

    }

    private static final Duration CORNERS = Duration.millis(160);

    private final class Entry {

        final String id;
        final Stage stage;
        final Region shape;
        final DoubleProperty[] radii = new DoubleProperty[4];
        /** Los lados tapados enteros por vecinas: los de la izquierda y arriba pierden su borde. */
        Sides joined = Sides.NONE;
        /** Los lados apoyados, en parte o enteros, en una vecina o en el borde de la pantalla. */
        Sides resting = Sides.NONE;
        double[] targetRadii = {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
        Timeline cornerAnimation;
        /** Destino de un deslizamiento fuera de un arrastre (al separarla del grupo). */
        double[] glideTo;

        Entry(String id, Stage stage, Region shape) {
            this.id = id;
            this.stage = stage;
            this.shape = shape;
            for (int i = 0; i < radii.length; i++) {
                radii[i] = new SimpleDoubleProperty(radius);
                radii[i].addListener(_ -> paint());
            }
        }

        Rect rect() {
            return new Rect(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
        }

        void paint() {
            painter.paint(shape, new double[]{radii[0].get(), radii[1].get(), radii[2].get(), radii[3].get()}, joined);
        }

    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private double radius = 10;
    private double margin;
    private double placeMargin = 16;
    private CornerPainter painter = CornerPainter.INLINE_STYLE;
    private Runnable onPlacesChanged = () -> { };

    /** El arrastre en curso. */
    private Entry dragged;
    private double pressX;
    private double pressY;
    private List<Entry> order = List.of();
    private List<Rect> startRects = List.of();
    private Set<Integer> moving = Set.of();
    private Magnet magnet;
    private boolean saveWhenSettled;

    private final AnimationTimer glide = new AnimationTimer() {
        private long last;

        @Override
        public void start() {
            last = 0;
            super.start();
        }

        @Override
        public void handle(long now) {
            double seconds = last == 0 ? 1.0 / 60 : Math.min(0.1, (now - last) / 1e9);
            last = now;
            step(seconds);
        }
    };

    /** Radio de las esquinas libres (10 por defecto). */
    public StickyWindows radius(double value) {
        radius = Math.max(0, value);
        entries.values().forEach(entry -> updateCorners(entry, false));
        return this;
    }

    /** Separación con el borde de la pantalla al pegarse (0 por defecto). */
    public StickyWindows margin(double value) {

        double before = margin;
        margin = Math.max(0, value);
        if (before != margin) {
            settleGroups(before);
        }
        return this;

    }

    /** Separación con el borde de la pantalla de las ventanas sin sitio guardado (16 por defecto). */
    public StickyWindows placeMargin(double value) {
        placeMargin = Math.max(0, value);
        return this;
    }

    public StickyWindows painter(CornerPainter value) {
        painter = value == null ? CornerPainter.INLINE_STYLE : value;
        entries.values().forEach(Entry::paint);
        return this;
    }

    /** Qué hacer cuando cambian las posiciones (para guardarlas con {@link #places()}). */
    public void setOnPlacesChanged(Runnable handler) {
        onPlacesChanged = handler == null ? () -> { } : handler;
    }

    // ------------------------------------------------------------------ ventanas

    /**
     * Registra una ventana.
     *
     * @param shape  el nodo cuyo fondo y borde se redondean (normalmente la raíz de la escena)
     * @param handle el nodo por el que se arrastra (puede ser el mismo)
     */
    public void add(String id, Stage stage, Region shape, Node handle) {

        remove(id);
        Entry entry = new Entry(id, stage, shape);
        entries.put(id, entry);
        entry.paint();
        handle.addEventHandler(MouseEvent.MOUSE_PRESSED, pressed(entry));
        handle.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (dragged == entry) {
                drag(event);
            }
        });
        handle.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            if (dragged == entry) {
                dragged = null;
                saveWhenSettled = true;
                if (!anyGliding()) {
                    settled();
                }
            }
        });
        // Escape durante un arrastre: el grupo vuelve a donde estaba y el arrastre se acaba (caso C24)
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && dragged != null && order.contains(dragged)) {
                cancelDrag();
                event.consume();
            }
        });
        // Al cambiar de tamaño sigue apoyada en los bordes de la pantalla que tocaba (caso C25)
        stage.widthProperty().addListener((o, was, now) -> resized(entry, was.doubleValue(), entry.stage.getHeight()));
        stage.heightProperty().addListener((o, was, now) -> resized(entry, entry.stage.getWidth(), was.doubleValue()));

    }

    private EventHandler<MouseEvent> pressed(Entry entry) {
        return event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                startDrag(entry, event);
            }
        };
    }

    /** Olvida una ventana (no la cierra). */
    public void remove(String id) {

        Entry entry = entries.remove(id);
        if (entry == null) {
            return;
        }
        if (dragged == entry) {
            dragged = null;
        }
        updateAllCorners();
        onPlacesChanged.run();

    }

    public boolean contains(String id) {
        return entries.containsKey(id);
    }

    /**
     * Le da sitio a una ventana ya mostrada (con su tamaño): el guardado si se ve en alguna pantalla; si no, abajo a la
     * derecha de la pantalla principal, encima de las que ya estén allí y pegada a ellas.
     */
    public void place(String id, double[] saved) {

        Entry entry = entries.get(id);
        if (entry == null) {
            return;
        }
        double width = entry.stage.getWidth();
        double height = entry.stage.getHeight();
        Rect wanted = Places.hasPlace(saved) ? new Rect(saved[0], saved[1], width, height) : null;
        if (wanted == null || !Places.isVisible(wanted, areas())) {
            List<Rect> others = new ArrayList<>();
            entries.values().stream().filter(other -> other != entry).forEach(other -> others.add(destination(other)));
            wanted = Places.fallback(width, height, toRect(Screen.getPrimary().getVisualBounds()), placeMargin, others);
        }
        entry.stage.setX(wanted.x());
        entry.stage.setY(wanted.y());
        updateAllCorners();

    }

    /** Dónde está cada ventana (su destino, si se está deslizando), en el orden en que se registraron. */
    public Map<String, double[]> places() {

        Map<String, double[]> places = new LinkedHashMap<>();
        entries.forEach((id, entry) -> {
            Rect rect = destination(entry);
            places.put(id, new double[]{rect.x(), rect.y()});
        });
        return places;

    }

    /** Si la ventana está unida a alguna otra. */
    public boolean isGrouped(String id) {

        List<Entry> list = new ArrayList<>(entries.values());
        int index = list.indexOf(entries.get(id));
        return index >= 0 && Groups.of(index, list.stream().map(this::destination).toList()).size() > 1;

    }

    /** La aparta de su grupo: 32 px en diagonal, hacia donde quepa, deslizándose. */
    public void detach(String id) {

        Entry entry = entries.get(id);
        if (entry == null) {
            return;
        }
        Rect rect = destination(entry);
        Rect target = Groups.detached(rect, areaFor(rect));
        saveWhenSettled = true;
        if (Platform.getPreferences().isReducedMotion()) {
            entry.stage.setX(target.x());
            entry.stage.setY(target.y());
            settled();
            return;
        }
        entry.glideTo = new double[]{target.x(), target.y()};
        glide.start();

    }

    /**
     * Pega los lados que se arrastran al cambiar el tamaño de una ventana (caso C22 y C23). Para las ventanas que la
     * aplicación deja redimensionar con sus propios tiradores: les pasa el rectángulo que querría el ratón y usa el
     * que devuelve.
     *
     * @param moving los lados que se arrastran
     */
    public Rect resizing(String id, Rect wanted, Sides moving, double minWidth, double minHeight) {

        Entry entry = entries.get(id);
        List<Rect> others = new ArrayList<>();
        entries.values().stream().filter(other -> other != entry && other.stage.isShowing())
                .forEach(other -> others.add(destination(other)));
        return Resizing.snap(wanted, moving, areaFor(wanted), others, margin, Magnet.DEFAULT_ENGAGE, minWidth, minHeight);

    }

    /** Si estaba apoyada en un borde de la pantalla, sigue en él con el tamaño nuevo. */
    private void resized(Entry entry, double oldWidth, double oldHeight) {

        if (dragged == null && entry.stage.isShowing() && entry.glideTo == null
                && !Double.isNaN(oldWidth) && !Double.isNaN(oldHeight) && oldWidth > 0 && oldHeight > 0) {
            Rect before = new Rect(entry.stage.getX(), entry.stage.getY(), oldWidth, oldHeight);
            Rect area = areaFor(before);
            Magnet held = new Magnet().margin(margin);
            held.adopt(before, area);
            Rect after = held.settle(entry.rect(), area, false);
            if (after.x() != entry.stage.getX() || after.y() != entry.stage.getY()) {
                entry.stage.setX(after.x());
                entry.stage.setY(after.y());
                saveWhenSettled = true;
                settled();
                return;
            }
        }
        updateAllCorners();

    }

    /**
     * Con otro margen, cada grupo apoyado en un borde de la pantalla se recoloca entero, deslizándose, para que no se
     * separe (caso C26).
     */
    private void settleGroups(double oldMargin) {

        List<Entry> list = new ArrayList<>(entries.values());
        List<Rect> rects = list.stream().map(this::destination).toList();
        java.util.Set<Integer> done = new java.util.HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            if (done.contains(i)) {
                continue;
            }
            Set<Integer> group = Groups.of(i, rects);
            done.addAll(group);
            double dx = 0;
            double dy = 0;
            for (int member : group) {
                Rect area = areaFor(rects.get(member));
                Magnet held = new Magnet().margin(oldMargin);
                held.adopt(rects.get(member), area);
                held.margin(margin);
                Rect to = held.settle(rects.get(member), area, false);
                if (dx == 0) {
                    dx = to.x() - rects.get(member).x();
                }
                if (dy == 0) {
                    dy = to.y() - rects.get(member).y();
                }
            }
            if (dx == 0 && dy == 0) {
                continue;
            }
            for (int member : group) {
                Entry entry = list.get(member);
                Rect to = rects.get(member).shifted(dx, dy);
                if (Platform.getPreferences().isReducedMotion() || !entry.stage.isShowing()) {
                    entry.stage.setX(to.x());
                    entry.stage.setY(to.y());
                } else {
                    entry.glideTo = new double[]{to.x(), to.y()};
                }
            }
        }
        saveWhenSettled = true;
        if (anyGliding()) {
            glide.start();
        } else {
            settled();
        }

    }

    /** Escape: el grupo que se arrastraba vuelve a su sitio sin deslizarse, y el arrastre termina. */
    private void cancelDrag() {

        for (int i : moving) {
            order.get(i).stage.setX(startRects.get(i).x());
            order.get(i).stage.setY(startRects.get(i).y());
        }
        dragged = null;
        moving = Set.of();
        magnet = null;
        glide.stop();
        updateAllCorners();

    }

    // ------------------------------------------------------------------ arrastre

    private void startDrag(Entry entry, MouseEvent event) {

        dragged = entry;
        pressX = event.getScreenX();
        pressY = event.getScreenY();
        order = new ArrayList<>(entries.values());
        order.forEach(one -> one.glideTo = null);
        startRects = order.stream().map(this::destination).toList();
        int index = order.indexOf(entry);
        moving = event.isAltDown() ? Set.of(index) : Groups.of(index, startRects);
        magnet = new Magnet().margin(margin);
        magnet.adopt(startRects.get(index), areaFor(startRects.get(index)));

    }

    private void drag(MouseEvent event) {

        int index = order.indexOf(dragged);
        Rect start = startRects.get(index);
        Rect free = start.shifted(event.getScreenX() - pressX, event.getScreenY() - pressY);
        List<Magnet.Neighbor> neighbors = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            if (!moving.contains(i)) {
                neighbors.add(new Magnet.Neighbor(order.get(i).id, startRects.get(i)));
            }
        }
        magnet.drag(free, neighbors, areaFor(free));
        if (Platform.getPreferences().isReducedMotion()) {
            magnet.skipGlide();
        }
        moveGroup(magnet.current());
        // Las esquinas cambian ya mientras se arrastra: se ve que se van a pegar antes de soltar
        updateCorners(order, destinations());
        if (magnet.isGliding()) {
            glide.start();
        }

    }

    /** Pone el grupo que se arrastra en la posición dada para la ventana que lleva el ratón. */
    private void moveGroup(Rect draggedAt) {

        int index = order.indexOf(dragged == null ? order.get(0) : dragged);
        Rect start = startRects.get(index);
        double dx = draggedAt.x() - start.x();
        double dy = draggedAt.y() - start.y();
        for (int i : moving) {
            Stage stage = order.get(i).stage;
            stage.setX(startRects.get(i).x() + dx);
            stage.setY(startRects.get(i).y() + dy);
        }

    }

    /** Dónde acabará cada ventana del arrastre en curso. */
    private List<Rect> destinations() {

        int index = order.indexOf(dragged);
        Rect start = startRects.get(index);
        double dx = magnet.target().x() - start.x();
        double dy = magnet.target().y() - start.y();
        return Groups.shift(startRects, moving, dx, dy);

    }

    // ------------------------------------------------------------------ deslizamiento

    private boolean anyGliding() {
        return (magnet != null && magnet.isGliding()) || entries.values().stream().anyMatch(entry -> entry.glideTo != null);
    }

    private void step(double seconds) {

        if (magnet != null && magnet.isGliding() && !moving.isEmpty()) {
            moveGroup(magnet.advance(seconds));
        }
        double share = 1 - Math.exp(-seconds / Magnet.GLIDE_SECONDS);
        for (Entry entry : entries.values()) {
            if (entry.glideTo == null) {
                continue;
            }
            double x = entry.stage.getX();
            double y = entry.stage.getY();
            if (Math.abs(entry.glideTo[0] - x) < 0.5 && Math.abs(entry.glideTo[1] - y) < 0.5) {
                entry.stage.setX(entry.glideTo[0]);
                entry.stage.setY(entry.glideTo[1]);
                entry.glideTo = null;
            } else {
                entry.stage.setX(x + (entry.glideTo[0] - x) * share);
                entry.stage.setY(y + (entry.glideTo[1] - y) * share);
            }
        }
        if (!anyGliding()) {
            glide.stop();
            if (dragged == null) {
                settled();
            }
        }

    }

    private void settled() {

        if (dragged == null) {
            moving = Set.of();
            magnet = null;
        }
        updateAllCorners();
        if (saveWhenSettled) {
            saveWhenSettled = false;
            onPlacesChanged.run();
        }

    }

    private Rect destination(Entry entry) {

        if (entry.glideTo != null) {
            return entry.rect().at(entry.glideTo[0], entry.glideTo[1]);
        }
        if (magnet != null && !moving.isEmpty()) {
            int index = order.indexOf(entry);
            if (index >= 0 && moving.contains(index) && order.size() == startRects.size()) {
                return destinations().get(index);
            }
        }
        return entry.rect();

    }

    // ------------------------------------------------------------------ esquinas

    private void updateAllCorners() {

        List<Entry> list = new ArrayList<>(entries.values());
        updateCorners(list, list.stream().map(this::destination).toList());

    }

    private void updateCorners(List<Entry> list, List<Rect> rects) {

        for (int i = 0; i < list.size(); i++) {
            Entry entry = list.get(i);
            Sides screen = Groups.touchingArea(rects.get(i), areaFor(rects.get(i)), 1);
            entry.joined = Groups.fullyJoinedSides(i, rects);
            entry.resting = Groups.joinedSides(i, rects).or(screen);
            entry.targetRadii = screen.corners(radius, Groups.coveredCorners(i, rects));
            updateCorners(entry, true);
        }

    }

    private void updateCorners(Entry entry, boolean animate) {

        double[] target = Double.isNaN(entry.targetRadii[0]) ? entry.resting.corners(radius) : entry.targetRadii;
        boolean same = true;
        for (int i = 0; i < target.length; i++) {
            same &= Math.abs(entry.radii[i].get() - target[i]) < 0.01;
        }
        if (same) {
            entry.paint();
            return;
        }
        if (entry.cornerAnimation != null) {
            entry.cornerAnimation.stop();
        }
        if (!animate || !entry.stage.isShowing() || Platform.getPreferences().isReducedMotion()) {
            for (int i = 0; i < target.length; i++) {
                entry.radii[i].set(target[i]);
            }
            entry.paint();
            return;
        }
        KeyValue[] values = new KeyValue[target.length];
        for (int i = 0; i < target.length; i++) {
            values[i] = new KeyValue(entry.radii[i], target[i], Interpolator.EASE_BOTH);
        }
        entry.cornerAnimation = new Timeline(new KeyFrame(CORNERS, values));
        entry.cornerAnimation.play();
        entry.paint();

    }

    // ------------------------------------------------------------------ pantallas

    private static Rect toRect(Rectangle2D bounds) {
        return new Rect(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
    }

    private static List<Rect> areas() {
        return Screen.getScreens().stream().map(Screen::getVisualBounds).map(StickyWindows::toRect).toList();
    }

    /** El área de trabajo de la pantalla en la que está la mayor parte de la ventana (o la principal). */
    private static Rect areaFor(Rect window) {

        Rect best = toRect(Screen.getPrimary().getVisualBounds());
        double most = window.intersection(best);
        for (Rect area : areas()) {
            double shared = window.intersection(area);
            if (shared > most) {
                most = shared;
                best = area;
            }
        }
        return best;

    }

    /** Solo para las pruebas: los lados apoyados (en una vecina o en el borde de la pantalla) de una ventana. */
    Sides restingSides(String id) {
        Entry entry = entries.get(id);
        return entry == null ? Sides.NONE : entry.resting;
    }

    /** Solo para las pruebas: los radios de las esquinas de una ventana ahora mismo. */
    double[] radii(String id) {
        Entry entry = entries.get(id);
        return entry == null ? new double[0]
                : new double[]{entry.radii[0].get(), entry.radii[1].get(), entry.radii[2].get(), entry.radii[3].get()};
    }

}
