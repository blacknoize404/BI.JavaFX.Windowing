package bi.javafx.windowing.geometry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Dónde está cada ventana, para guardarlo entre sesiones: «id@x,y;id@x,y». Lee con tolerancia: una posición
 * ilegible deja la ventana sin sitio ({@code NaN}) y una entrada vacía se salta.
 */
public final class Places {

    private Places() {
    }

    public static Map<String, double[]> parse(String text) {

        Map<String, double[]> places = new LinkedHashMap<>();
        for (String entry : (text == null ? "" : text).split(";")) {
            String clean = entry.strip();
            if (clean.isEmpty()) {
                continue;
            }
            int at = clean.indexOf('@');
            String id = at < 0 ? clean : clean.substring(0, at).strip();
            double[] place = {Double.NaN, Double.NaN};
            if (at >= 0) {
                String[] parts = clean.substring(at + 1).split(",");
                try {
                    if (parts.length == 2) {
                        place = new double[]{Double.parseDouble(parts[0].strip()), Double.parseDouble(parts[1].strip())};
                    }
                } catch (NumberFormatException ignored) {
                    // ilegible: sin sitio
                }
            }
            if (!id.isEmpty()) {
                places.putIfAbsent(id, place);
            }
        }
        return places;

    }

    public static String format(Map<String, double[]> places) {

        return places.entrySet().stream().map(entry -> {
            double[] place = entry.getValue();
            return place == null || !hasPlace(place) ? entry.getKey()
                    : entry.getKey() + "@" + Math.round(place[0]) + "," + Math.round(place[1]);
        }).collect(Collectors.joining(";"));

    }

    public static boolean hasPlace(double[] place) {
        return place != null && place.length == 2 && !Double.isNaN(place[0]) && !Double.isNaN(place[1]);
    }

    /** Si una ventana en ese sitio se ve en alguna pantalla (al menos una franja de su parte de arriba). */
    public static boolean isVisible(Rect window, List<Rect> areas) {

        Rect strip = new Rect(window.x(), window.y(), Math.max(1, window.width()), Math.min(20, Math.max(1, window.height())));
        return areas.stream().anyMatch(area -> strip.intersection(area) > 0);

    }

    /**
     * Sitio para una ventana sin posición: abajo a la derecha del área, a {@code margin}, y encima de las que ya estén
     * allí, pegada a ellas.
     */
    public static Rect fallback(double width, double height, Rect area, double margin, List<Rect> others) {

        Rect candidate = new Rect(area.right() - width - margin, area.bottom() - height - margin, width, height);
        for (int guard = 0; guard < 100 && candidate.y() > area.y(); guard++) {
            double top = Double.NaN;
            for (Rect other : others) {
                if (candidate.intersection(other) > 1) {
                    top = Double.isNaN(top) ? other.y() : Math.min(top, other.y());
                }
            }
            if (Double.isNaN(top)) {
                break;
            }
            candidate = candidate.at(candidate.x(), top - height);
        }
        return candidate;

    }

}
