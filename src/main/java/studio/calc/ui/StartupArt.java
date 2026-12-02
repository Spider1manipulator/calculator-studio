package studio.calc.ui;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.Image;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

/** 在同一个工作台窗口播放短片，第一次键盘输入仍交给表达式编辑器。 */
public final class StartupArt extends AnimationTimer {
    private final Canvas canvas = new Canvas();
    private final Scene scene;
    private final StackPane root;
    private final Image orbit = new Image(StartupArt.class.getResource("/studio/calc/orbit.png").toExternalForm());
    private final EventHandler<KeyEvent> skipKey = event -> finish();
    private long start;
    private long lastFrame;

    private StartupArt(Scene scene) {
        this.scene = scene;
        root = (StackPane) scene.lookup("#workspaceContent");
        canvas.setId("startupArt");
        canvas.setManaged(false);
        canvas.widthProperty().bind(root.widthProperty());
        canvas.heightProperty().bind(root.heightProperty());
        canvas.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> { finish(); e.consume(); });
        root.getChildren().add(canvas);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, skipKey);
        draw(0);
        start();
    }

    public static void show(Scene scene) {
        if (!Platform.getPreferences().isReducedMotion()) new StartupArt(scene);
    }

    @Override public void handle(long now) {
        if (start == 0) start = now;
        double p = (now - start) / 2_200_000_000.0;
        if (p >= 1 || scene.getWindow() == null || !scene.getWindow().isShowing()) {
            finish();
        } else if (now - lastFrame >= 30_000_000) {
            draw(p);
            canvas.setOpacity(Math.min(1, (1 - p) / .07));
            lastFrame = now;
        }
    }

    private void finish() {
        stop();
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, skipKey);
        root.getChildren().remove(canvas);
        canvas.widthProperty().unbind();
        canvas.heightProperty().unbind();
    }

    private void draw(double progress) {
        double w = canvas.getWidth(), h = canvas.getHeight();
        if (w <= 0 || h <= 0) return;
        var g = canvas.getGraphicsContext2D();
        double cx = w / 2, cy = h * .44;
        g.setFill(Color.web("#0c0b1b"));
        g.fillRect(0, 0, w, h);
        // 透视框以同一消失点缓慢向外移动，中心为静止的阅读区。
        g.setStroke(Color.web("#28203e"));
        for (int i = -6; i <= 6; i++) {
            double x = cx + i * w / 7;
            g.strokeLine(cx + (x-cx)*.42, cy + (h-cy)*.42, x, h);
            g.strokeLine(cx + (x-cx)*.42, cy*.58, x, 0);
        }
        for (int i = 0; i < 9; i++) {
            double t = Math.pow((i + progress * .8) / 9, 2);
            double scale = .42 + t * .85;
            g.setStroke(Color.web(i % 3 == 0 ? "#443260" : "#231e38"));
            g.strokeRect(cx*(1-scale), cy*(1-scale), w*scale, h*scale);
        }
        drawPackets(g, w, h, progress);
        double artWidth = Math.min(w*.8, 590);
        double settle = Math.pow(1-Math.min(progress/.55,1), 3);
        g.setImageSmoothing(false);
        g.drawImage(orbit, cx-artWidth/2, cy-artWidth*.195-12+settle*15, artWidth, artWidth*.39);
        double titleY = cy + Math.min(artWidth*.21, h*.18);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFill(Color.web("#f4ecff"));
        g.setFont(Font.font("Microsoft YaHei UI",FontWeight.BOLD,Math.min(38,w/18)));
        g.fillText("弦算",cx,titleY);
        g.setFont(Font.font("Consolas",FontWeight.BOLD,15));
        g.setFill(Color.web("#bca9f6"));
        g.fillText("C A L C U L A T O R   S T U D I O",cx,titleY+27);
    }

    private record Stream(double x, double hit, double travel, int rows, int bits, Color color) {}
    private static final Font CODE = Font.font("Consolas", FontWeight.BOLD, 12);
    private static final Color HEAD_INK = Color.web("#e0f3ff");
    private static final Color[] INKS = {Color.web("#a18ce0"), Color.web("#77bae1"), Color.web("#b4a0ef")};
    private final Stream[] streams = createRain();

    private static Stream[] createRain() {
        var rng = java.util.concurrent.ThreadLocalRandom.current();
        Stream[] drops = new Stream[108];
        for (int i = 0; i < drops.length; i++) {
            double hit = .065 + .86 * (i + rng.nextDouble()) / drops.length;
            drops[i] = new Stream(rng.nextDouble(.008, .992), hit, rng.nextDouble(.22, .49),
                    rng.nextInt(5, 16), rng.nextInt(), INKS[rng.nextInt(INKS.length)]);
        }
        return drops;
    }

    private void drawPackets(javafx.scene.canvas.GraphicsContext g, double w, double h, double p) {
        double width = Math.rint(w * .865), left = (w - width) * .5;
        double base = Math.rint(h * .91);
        int landed = 0;
        g.setFont(CODE);
        g.setTextAlign(TextAlignment.CENTER);
        for (Stream stream : streams) {
            double x = Math.rint(left + width * stream.x);
            double age = p - stream.hit;
            if (age >= 0) {
                landed++;
                if (age < .085) {
                    double t = age / .085;
                    g.setGlobalAlpha(1 - t);
                    for (int n = 0; n < 8; n++) {
                        int noise = stream.bits >>> (n * 3);
                        double dx = (n - 3.5) * (3 + (noise & 3));
                        double dy = -(17 + (noise & 31)) * t + 27 * t * t;
                        g.setFill(n % 3 == 0 ? Color.WHITE : stream.color);
                        g.fillRect(Math.rint(x + dx*t), Math.rint(base + dy), 2, 3);
                    }
                }
                continue;
            }
            double t = 1 + age / stream.travel;
            if (t <= 0) continue;
            double head = base * (.65 * t + .35 * t * t);
            for (int row = 0; row < stream.rows; row++) {
                double y = head - row * 12;
                if (y < 0) break;
                // 中央铭牌后方降低亮度，让星球轮廓与标题清晰。
                double dx = (x-w*.5)/(w*.36), dy = (y-h*.48)/(h*.28);
                double contrast = Math.clamp(dx*dx+dy*dy, .14, 1);
                g.setGlobalAlpha((1 - row / (double) stream.rows) * .86 * contrast);
                g.setFill(row == 0 ? HEAD_INK : stream.color);
                g.fillText(((stream.bits >>> row) & 1) == 0 ? "0" : "1", x, y);
            }
        }
        g.setGlobalAlpha(1);
        g.setFill(Color.web("#383047"));
        g.fillRect(left, base, width, 6);
        double fraction = landed / (double) streams.length;
        g.setFill(PROGRESS_INK);
        g.save();
        g.translate(left, base);
        g.scale(width, 1);
        g.fillRect(0, 0, fraction, 6);
        g.restore();
        g.setFill(Color.web("#0c0b1b"));
        for (int i = 1; i < 64; i++) g.fillRect(Math.rint(left + width*i/64), base, 2, 6);
        g.setFill(Color.web("#bcafd8"));
        g.setTextAlign(TextAlignment.RIGHT);
        g.fillText(Math.round(fraction * 100) + "%", left + width, base + 22);
        g.setTextAlign(TextAlignment.CENTER);
    }

    private static final javafx.scene.paint.LinearGradient PROGRESS_INK = new javafx.scene.paint.LinearGradient(
            0, 0, 1, 0, false, javafx.scene.paint.CycleMethod.NO_CYCLE,
            new javafx.scene.paint.Stop(0, Color.web("#aa83ff")),
            new javafx.scene.paint.Stop(1, Color.web("#98e2ff")));
}
