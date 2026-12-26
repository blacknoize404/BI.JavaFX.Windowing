/**
 * Ventanas que se pegan entre sí y a los bordes de la pantalla, como las de Winamp: grupos que se mueven juntos,
 * histéresis para que no salten, deslizamientos y esquinas que se vuelven rectas donde se apoyan. La geometría
 * ({@code bi.javafx.windowing.geometry}) no depende de JavaFX. Mismo comportamiento que {@code BI.Windowing} de .NET.
 */
module bi.javafx.windowing {
    requires transitive javafx.graphics;
    exports bi.javafx.windowing;
    exports bi.javafx.windowing.geometry;
}
