package studio.calc.ui;

import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

/** 单色工具图标继承 CSS 主题颜色，仪表装饰使用同一套深浅色。 */
final class InstrumentGraphics {
    private InstrumentGraphics() {}

    enum Icon {
        HISTORY("M3 5 L3 10 L8 10 M3.5 9 A8 8 0 1 1 4.2 16 M12 6.8 L12 12 L15.5 14"),
        SUN("M12 2 L12 4 M12 20 L12 22 M2 12 L4 12 M20 12 L22 12 M4.9 4.9 L6.4 6.4 M17.6 17.6 L19.1 19.1 M4.9 19.1 L6.4 17.6 M17.6 6.4 L19.1 4.9 M16.5 12 A4.5 4.5 0 1 1 7.5 12 A4.5 4.5 0 1 1 16.5 12"),
        MOON("M20.4 14.3 A8.6 8.6 0 0 1 9.7 3.6 A8.7 8.7 0 1 0 20.4 14.3 Z"),
        SOUND("M3 9 L7 9 L12 5 L12 19 L7 15 L3 15 Z M16 8 Q20 12 16 16 M19 5 Q25 12 19 19"),
        MUTE("M3 9 L7 9 L12 5 L12 19 L7 15 L3 15 Z M16 9 L22 15 M22 9 L16 15"),
        COPY("M8 7 L8 3 L20 3 L20 15 L16 15 M4 8 L15 8 L15 20 L4 20 Z"),
        CLOSE("M6 6 L18 18 M18 6 L6 18"),
        COLLAPSE("M14 6 L8 12 L14 18"),
        EXPAND("M9 6 L15 12 L9 18"),
        BACKSPACE("M9 5 L21 5 L21 19 L9 19 L2 12 Z M11 9 L17 15 M17 9 L11 15"),
        KEYPAD("M3 3 L9 3 L9 9 L3 9 Z M15 3 L21 3 L21 9 L15 9 Z M3 15 L9 15 L9 21 L3 21 Z M15 15 L21 15 L21 21 L15 21 Z"),
        FUNCTION("M5 19 Q8 21 9 17 L12 6 Q13 2 17 4 M6 10 L16 10"),
        MORE("M5 8 L12 15 L19 8"),
        KEYBOARD("M2 5 L22 5 L22 19 L2 19 Z M5 9 L6 9 M9 9 L10 9 M13 9 L14 9 M17 9 L18 9 M6 14 L8 14 M10 14 L17 14");

        final String path;
        Icon(String path) { this.path = path; }
    }

    static Region icon(Icon icon, int size) {
        SVGPath path = new SVGPath();
        path.setContent(icon.path);
        path.getStyleClass().add("icon-path");
        path.setScaleX(size / 23.0);
        path.setScaleY(size / 23.0);
        javafx.scene.layout.StackPane holder = new javafx.scene.layout.StackPane(path);
        holder.setMinSize(size, size);
        holder.setPrefSize(size, size);
        holder.setMaxSize(size, size);
        holder.setMouseTransparent(true);
        return holder;
    }

    static Region mark() {
        var resource = java.util.Objects.requireNonNull(InstrumentGraphics.class.getResource("/studio/calc/icon.png"));
        var mark = new javafx.scene.image.ImageView(resource.toExternalForm());
        mark.setFitWidth(42);
        mark.setFitHeight(42);
        mark.setSmooth(false);
        return new javafx.scene.layout.StackPane(mark);
    }
}
