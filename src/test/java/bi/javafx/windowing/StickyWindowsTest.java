package bi.javafx.windowing;

import bi.javafx.windowing.geometry.Rect;
import bi.javafx.windowing.geometry.Sides;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real windows on the headless platform: placing, joined corners and detaching. */
class StickyWindowsTest {

    @BeforeAll
    static void toolkit() throws Exception {

        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);

    }

    private static <T> T onFx(Callable<T> task) throws Exception {

        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(task.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.get(30, TimeUnit.SECONDS);

    }

    private static Stage window(StickyWindows windows, String id) {

        StackPane root = new StackPane();
        root.setPrefSize(220, 100);
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        stage.setScene(scene);
        stage.show();
        stage.sizeToScene();
        windows.add(id, stage, root, root);
        windows.place(id, null);
        return stage;

    }

    @Test
    void newWindowsStackJoinedAndTheirJoinedCornersBecomeSquare() throws Exception {

        StickyWindows windows = new StickyWindows();
        AtomicInteger saved = new AtomicInteger();
        windows.setOnPlacesChanged(saved::incrementAndGet);
        Stage[] stages = onFx(() -> new Stage[]{window(windows, "a"), window(windows, "b")});

        assertEquals(stages[0].getY(), stages[1].getY() + stages[1].getHeight(), 0.5, "b sits right on top of a");
        assertTrue(onFx(() -> windows.isGrouped("a") && windows.isGrouped("b")));
        assertEquals(new Sides(false, true, false, false), onFx(() -> windows.restingSides("a")));
        assertEquals(new Sides(false, false, false, true), onFx(() -> windows.restingSides("b")));
        Thread.sleep(400); // the corner transition
        assertArrayEquals(new double[]{0, 0, 10, 10}, onFx(() -> windows.radii("a")), 0.01);
        assertArrayEquals(new double[]{10, 10, 0, 0}, onFx(() -> windows.radii("b")), 0.01);

        // Detaching glides it away and the corners round again
        onFx(() -> {
            windows.detach("b");
            return null;
        });
        Thread.sleep(600);
        assertFalse(onFx(() -> windows.isGrouped("b")));
        assertArrayEquals(new double[]{10, 10, 10, 10}, onFx(() -> windows.radii("a")), 0.01);
        assertTrue(saved.get() > 0, "the new places were announced");

        Map<String, double[]> places = onFx(windows::places);
        assertEquals(stages[1].getX(), places.get("b")[0], 0.5);
        onFx(() -> {
            stages[0].hide();
            stages[1].hide();
            return null;
        });

    }

    @Test
    void aSavedPlaceThatIsStillOnScreenIsKept() throws Exception {

        StickyWindows windows = new StickyWindows();
        Stage stage = onFx(() -> {
            Stage one = window(windows, "x");
            windows.place("x", new double[]{120, 140});
            return one;
        });
        assertEquals(120, onFx(stage::getX), 0.5);
        assertEquals(140, onFx(stage::getY), 0.5);
        onFx(() -> {
            windows.place("x", new double[]{-50_000, 140});
            return null;
        });
        assertTrue(onFx(stage::getX) > 0, "off every screen, it goes to the default place");
        onFx(() -> {
            stage.hide();
            return null;
        });

    }

    private static Stage windowAt(StickyWindows windows, String id, double x, double y) {
        Stage stage = window(windows, id);
        windows.place(id, new double[]{x, y});
        return stage;
    }

    private static void mouse(javafx.scene.Node node, javafx.event.EventType<MouseEvent> type, double screenX, double screenY) {
        javafx.event.Event.fireEvent(node, new MouseEvent(type, 5, 5, screenX, screenY, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null));
    }

    @Test
    void c24_escape_returnsTheWholeGroup() throws Exception {

        StickyWindows windows = new StickyWindows();
        Rect area = onFx(() -> toRect(Screen.getPrimary().getVisualBounds()));
        double x = area.x() + 500;
        double y = area.y() + 300;
        Stage[] stages = onFx(() -> new Stage[]{windowAt(windows, "a", x, y), windowAt(windows, "b", x + 220, y)});
        onFx(() -> {
            javafx.scene.Node handle = stages[0].getScene().getRoot();
            mouse(handle, MouseEvent.MOUSE_PRESSED, x + 10, y + 10);
            mouse(handle, MouseEvent.MOUSE_DRAGGED, x + 110, y + 210);
            return null;
        });
        assertEquals(x + 100 + 220, onFx(stages[1]::getX), 0.5, "b moves with a");
        onFx(() -> {
            javafx.event.Event.fireEvent(stages[0], new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                    false, false, false, false));
            return null;
        });
        assertEquals(x, onFx(stages[0]::getX), 0.5);
        assertEquals(y, onFx(stages[0]::getY), 0.5);
        assertEquals(x + 220, onFx(stages[1]::getX), 0.5);
        // The drag is over: moving the mouse no longer moves anything
        onFx(() -> {
            mouse(stages[0].getScene().getRoot(), MouseEvent.MOUSE_DRAGGED, x + 160, y + 210);
            return null;
        });
        assertEquals(x, onFx(stages[0]::getX), 0.5);
        hide(stages);

    }

    @Test
    void c25_growingAtTheRightEdge_keepsItAtTheEdge() throws Exception {

        StickyWindows windows = new StickyWindows();
        Rect area = onFx(() -> toRect(Screen.getPrimary().getVisualBounds()));
        Stage stage = onFx(() -> windowAt(windows, "a", area.right() - 220, area.y() + 300));
        onFx(() -> {
            stage.setWidth(260);
            return null;
        });
        assertEquals(area.right() - 260, onFx(stage::getX), 0.5);
        hide(stage);

    }

    @Test
    void c26_changingTheMargin_movesTheWholeGroup() throws Exception {

        StickyWindows windows = new StickyWindows();
        Rect area = onFx(() -> toRect(Screen.getPrimary().getVisualBounds()));
        Stage[] stages = onFx(() -> new Stage[]{windowAt(windows, "a", area.x(), area.y() + 300),
                windowAt(windows, "b", area.x() + 220, area.y() + 300)});
        onFx(() -> {
            windows.margin(16);
            return null;
        });
        Thread.sleep(600);
        assertEquals(area.x() + 16, onFx(stages[0]::getX), 0.5);
        assertEquals(area.x() + 236, onFx(stages[1]::getX), 0.5);
        hide(stages);

    }

    private static Rect toRect(javafx.geometry.Rectangle2D bounds) {
        return new Rect(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
    }

    private static void hide(Stage... stages) throws Exception {
        onFx(() -> {
            for (Stage stage : stages) {
                stage.hide();
            }
            return null;
        });
    }

}
