package studio.calc.ui;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

/** 用同一个画布绘制短时反馈，按键仍接收所有指针事件。 */
final class PixelScatter extends Pane {
    private record Dot(double vx, double vy, int size, Color color) {}
    private record Burst(long start, double x, double y, Dot[] dots, String word, Color ink) {}
    private final Canvas canvas = new Canvas();
    private final ArrayList<Burst> bursts = new ArrayList<>();
    private static final Font FONT = Font.font("Consolas", 11);
    private final AnimationTimer timer = new AnimationTimer() {
        @Override public void handle(long now) { draw(now); }
    };

    PixelScatter() {
        setMouseTransparent(true);
        setPickOnBounds(false);
        canvas.setManaged(false);
        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());
        getChildren().add(canvas);
    }

    void emit(Button key, boolean dark) {
        if (Platform.getPreferences().isReducedMotion() || key.getScene() == null) return;
        Bounds b = sceneToLocal(key.localToScene(key.getBoundsInLocal()));
        double x = b.getMaxX() - 10, y = b.getMaxY() - 9;
        double direction = x + 76 < getWidth() ? 1 : -1;
        var rng = ThreadLocalRandom.current();
        Color blue = Color.web(dark ? "#79d9ff" : "#146590");
        Color violet = Color.web(dark ? "#d5a6ff" : "#782fad");
        Dot[] dots = new Dot[15];
        for (int i = 0; i < dots.length; i++) {
            dots[i] = new Dot(direction * rng.nextDouble(8, 74), rng.nextDouble(-42, 10),
                    rng.nextInt(2, 6), i % 2 == 0 ? blue : violet);
        }
        String word = rng.nextBoolean() ? "0x" + Integer.toHexString(rng.nextInt(16, 256)).toUpperCase(java.util.Locale.ROOT) : "";
        if (bursts.size() >= 10) bursts.removeFirst();
        bursts.add(new Burst(System.nanoTime(), x, y, dots, word, violet));
        timer.start();
    }

    private void draw(long now) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, getWidth(), getHeight());
        bursts.removeIf(b -> now - b.start >= 590_000_000L);
        if (bursts.isEmpty()) { timer.stop(); return; }
        g.setFont(FONT);
        for (Burst b : bursts) {
            double p = Math.max(0, (now - b.start) / 590_000_000.0);
            g.setGlobalAlpha(Math.min(1, (1 - p) * 2));
            for (Dot d : b.dots) {
                g.setFill(d.color);
                g.fillRect(Math.rint(b.x + d.vx * p), Math.rint(b.y + d.vy * p + 55 * p * p), d.size, d.size);
            }
            g.setFill(b.ink);
            g.fillText(b.word, Math.min(getWidth()-30, b.x+6+8*p), b.y-3-7*p);
        }
        g.setGlobalAlpha(1);
    }
    void stop() { timer.stop(); bursts.clear(); }
}
