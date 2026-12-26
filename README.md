# BI.JavaFX.Windowing

Windows that stick to each other and to the edges of the screen, the way Winamp's did, for JavaFX. It is the Java
module `bi.javafx.windowing` (Java 27, JavaFX 27) and behaves exactly like its .NET sibling `BI.Windowing`: both follow
the same specification and test the same cases.

- **Sticking:** a dragged window snaps to the edges of other windows and of the screen's work area, and lines up with
  the window it sticks to (top with top, left with left).
- **No jitter:** it engages at 20 px and does not let go until 32 px, so one pixel of mouse never flips it back and
  forth.
- **Gliding:** engaging or letting go never jumps: the window slides into place. Dragged freely, it follows the mouse
  with no delay.
- **Groups:** windows that touch side by side move together. Hold Alt to drag only one; `detach` slides one out of
  its group.
- **Corners:** the corners of a side that rests on another window or on the screen edge become square, with a short
  transition, and two joined windows share a single border line.
- **Places:** `places()` and `place(id, saved)` save and restore where each window was. A place that is no longer
  on any screen falls back to the bottom right of the main one, stacked on the others.
- **Reduced motion:** with the system setting on, everything lands at once.

The geometry (`bi.javafx.windowing.geometry`: `Rect`, `Magnet`, `Groups`, `Sides`, `Places`) has no JavaFX
dependency and is tested without a screen.

```java
StickyWindows windows = new StickyWindows();
windows.setOnPlacesChanged(() -> save(Places.format(windows.places())));

stage.show();
windows.add("web", stage, root, root);           // the shape to round, and the node to drag by
windows.place("web", Places.parse(saved).get("web"));
```

## License

Apache License 2.0. See [LICENSE](LICENSE).
