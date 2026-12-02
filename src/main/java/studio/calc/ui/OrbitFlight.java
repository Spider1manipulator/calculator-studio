package studio.calc.ui;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

/** 球面纹理和轨道各自绕轴运动，喷流粒子按喷射时刻独立衰减。 */
final class OrbitFlight extends Canvas {
    private static final double FLIGHT_SECONDS = 1.15, PLUME_LIFE = .8;
    private static final double TAU = Math.PI * 2;
    private static final Image SURFACE = new Image(OrbitFlight.class.getResource("/studio/calc/orbit-turn.png").toExternalForm());
    private static final String[] ROCKET = {
        "....r....","...rrr...","...rhr...","..wwwww..","..wbbww..",
        "..wbcbw..","..wwwww..",".bwwwwwb.","bb.wws.bb","b..sss..b","...oyo..."
    };
    private static final Color[] HULL = {
        Color.web("#e64155"), Color.web("#ff9491"), Color.web("#fff6ed"), Color.web("#5367b0"),
        Color.web("#9ae9ff"), Color.web("#8f9cbe"), Color.web("#ff975a"), Color.web("#ffe29a")
    };
    private static final Color[] GAS = {
        Color.web("#fff4ca"), Color.web("#ffcf75"), Color.web("#ff956b"),
        Color.web("#ee85be"), Color.web("#a481d7"), Color.web("#857fc6")
    };
    private static final Color[] ROCKS = {Color.web("#eccffc"), Color.web("#96b5ff"), Color.web("#b4a4ea")};
    private boolean dark = true;
    private double seconds = FLIGHT_SECONDS + PLUME_LIFE;
    // basePhase 记录四分之一圈动作的起点，首个静止画面取零相位。
    private double basePhase = -.25;
    private long started;
    private final AnimationTimer clock = new AnimationTimer() {
        @Override public void handle(long now) {
            seconds = Math.max(0, (now - started) / 1e9);
            paint();
            if (seconds >= FLIGHT_SECONDS + PLUME_LIFE) stop();
        }
    };

    OrbitFlight() {
        setId("orbitFlight");
        setMouseTransparent(true);
        resizeArt(false);
    }

    void resizeArt(boolean compact) {
        double width = compact ? 130 : 226;
        if (getWidth() == width) return;
        setWidth(width);
        setHeight(compact ? 45 : 74);
        paint();
    }

    void theme(boolean value) { dark = value; paint(); }
    void stopFlight() { clock.stop(); }

    void launch() {
        if (Platform.getPreferences().isReducedMotion()) return;
        basePhase = phase() % 1;
        seconds = 0;
        started = System.nanoTime();
        paint();
        clock.start();
    }

    private double phase() {
        double t = Math.clamp(seconds / FLIGHT_SECONDS, 0, 1);
        return basePhase + .25 * t*t*(3-2*t);
    }

    private void paint() {
        GraphicsContext g = getGraphicsContext2D();
        g.clearRect(0, 0, getWidth(), getHeight());
        g.save();
        double scale = Math.min(getWidth()/226, getHeight()/74);
        g.translate(0, (getHeight() - 74*scale)/2);
        g.scale(scale, scale);
        g.setImageSmoothing(false);
        g.setFill(dark ? ROCKS[1] : HULL[3]);
        g.setGlobalAlpha(.58);
        for (int i = 0; i < 23; i++) g.fillRect((i*73+11)%224, (i*i*11+13)%70, i%7==0?3:1, 1);
        g.setGlobalAlpha(1);
        double t = Math.min(seconds / FLIGHT_SECONDS, 1);
        double pulse = Math.sin(Math.PI*t);
        double orbit = phase();
        g.save();
        g.translate(60 + pulse*Math.sin(36*t)*1.45, 32 + pulse*Math.sin(43*t)*.95);
        g.rotate(-14);
        ring(g, orbit, false, pulse);
        int frame = Math.floorMod((int)Math.round(orbit*2*64), 64);
        g.drawImage(SURFACE, frame%8*48, frame/8*48, 48, 48, -24, -24, 48, 48);
        ring(g, orbit, true, pulse);
        if (t > 0 && t < 1) {
            for (int i = 0; i < 22; i++) {
                double age = (t - (i%7)*.045) / .66;
                if (age <= 0 || age >= 1) continue;
                double angle = i*2.4;
                double distance = 24 + age*(9 + i%6*2);
                g.setFill(ROCKS[i%3]);
                g.setGlobalAlpha(Math.sin(Math.PI*age)*.9);
                g.fillRect(Math.rint(distance*Math.cos(angle)), Math.rint(distance*.68*Math.sin(angle)+5*age*age), 2, 2);
            }
        }
        g.restore();
        drawFlight(g);
        g.restore();
    }

    // 按深度分两次绘制；同一颗小行星可绕到球后，再从另一侧出现。
    private static void ring(GraphicsContext g, double phase, boolean front, double pulse) {
        g.setStroke(front ? ROCKS[2] : HULL[3]);
        g.setLineWidth(front ? 1.3 : 1);
        g.strokeArc(-48,-10,96,20,front ? 180 : 0,180,javafx.scene.shape.ArcType.OPEN);
        for (int i=0; i<39; i++) {
            double angle = TAU*(i/39.0 + phase) + Math.sin(i*17)*.045;
            if ((Math.sin(angle)>=0) != front) continue;
            double radius = 46 + i*7%8;
            double size = i%8==0 ? 3.5 : i%3==0 ? 2.4 : 1.5;
            g.setFill(ROCKS[i%3]);
            for (int j = pulse > .01 ? 4 : 0; j >= 0; j--) {
                double past = angle - j*.042*pulse;
                g.setGlobalAlpha(j==0 ? (front ? 1 : .68) : .28*(1-j/5.0)*pulse);
                g.fillRect(Math.rint(radius*Math.cos(past)), Math.rint((9+i%4)*Math.sin(past)), size, size);
            }
        }
        g.setGlobalAlpha(1);
    }

    private static double x(double t) { return 48 + 166*t; }
    private static double y(double t) { return 56 + 6*Math.sin(Math.PI*t) - 43*t*t; }
    private static double heading(double t) { return Math.atan2(6*Math.PI*Math.cos(Math.PI*t) - 86*t, 166); }

    private static double smoothStep(double start, double end, double t) {
        double u = Math.clamp((t-start)/(end-start), 0, 1);
        return u*u*(3-2*u);
    }

    private static double rocketScale(double t) { return 1 - .70*smoothStep(.54, 1, t); }
    private static double visibility(double t) {
        return smoothStep(0, .055, t) * (1 - smoothStep(.78, 1, t));
    }

    private void drawFlight(GraphicsContext g) {
        if (seconds >= FLIGHT_SECONDS+PLUME_LIFE) return;
        // 粒子沿用喷出时的远近和亮度，飞船淡出后余焰仍沿原轨迹消散。
        for (int i=0; i<110; i++) {
            double birth = i * FLIGHT_SECONDS/110;
            double age = seconds - birth;
            double life = PLUME_LIFE * (.77+.23*(i%7)/6);
            if (age < 0 || age >= life) continue;
            double f = age/life, t = birth/FLIGHT_SECONDS, axis = heading(t);
            double scale = rocketScale(t);
            double along = scale * (9 + age*(29+i%13));
            double drift = scale * (Math.sin(i*2.4)*(1+8*f) + 2*f*f);
            double px = x(t)-along*Math.cos(axis)-drift*Math.sin(axis);
            double py = y(t)-along*Math.sin(axis)+drift*Math.cos(axis);
            g.setFill(GAS[Math.min(GAS.length-1,(int)(f*GAS.length))]);
            g.setGlobalAlpha((1-f*f)*visibility(t));
            double size = Math.max(1, scale*(4 - 2*f));
            g.fillRect(Math.rint(px), Math.rint(py), size, size);
        }
        g.setGlobalAlpha(1);
        double t = seconds/FLIGHT_SECONDS;
        if (t>=1) return;
        g.save();
        g.translate(x(t),y(t));
        g.rotate(90+Math.toDegrees(heading(t)));
        double scale = rocketScale(t);
        g.scale(scale,scale);
        g.setGlobalAlpha(visibility(t));
        g.setFill(HULL[6]);
        g.fillRect(-2,8,4,5+Math.sin(seconds*68)*2);
        g.setFill(HULL[7]);
        g.fillRect(-1,8,2,4);
        for (int row=0; row<ROCKET.length; row++) {
            for (int col=0; col<ROCKET[row].length(); col++) {
                int index = "rhwbcsoy".indexOf(ROCKET[row].charAt(col));
                if (index<0) continue;
                g.setFill(HULL[index]);
                g.fillRect((col-4)*1.7,(row-5)*1.7,1.8,1.8);
            }
        }
        g.restore();
    }
}
