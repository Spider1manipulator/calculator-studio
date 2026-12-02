package studio.calc.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 低音量的短音在后台载入；无音频设备时不影响数字输入。 */
final class AudioFeedback implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "calculator-audio");
        thread.setDaemon(true);
        return thread;
    });
    enum Tone {
        KEY(680, 430, .045), RESULT(660, 990, .120), ERROR(360, 260, .085);
        final double first, second, duration;
        Tone(double first, double second, double duration) {
            this.first = first; this.second = second; this.duration = duration;
        }
    }
    private final java.util.EnumMap<Tone, Clip> clips = new java.util.EnumMap<>(Tone.class);
    private boolean unavailable;

    void play(Tone tone) {
        long requested = System.nanoTime();
        worker.execute(() -> {
            if (unavailable || System.nanoTime() - requested > 120_000_000) return;
            try {
                Clip clip = clips.get(tone);
                if (clip == null) {
                    int rate = 22050;
                    byte[] samples = new byte[(int) (rate * tone.duration) * 2];
                    for (int i = 0; i < samples.length / 2; i++) {
                        double t = i / (double) rate;
                        double mix = Math.min(1, t / (tone.duration * .6));
                        double envelope = Math.min(1, t / .003) * Math.exp(-3 * t / tone.duration)
                                * Math.min(1, (tone.duration - t) / .008);
                        double sound = (1 - mix) * Math.sin(2 * Math.PI * tone.first * t)
                                + mix * Math.sin(2 * Math.PI * tone.second * t);
                        short wave = (short) (2000 * envelope * sound);
                        samples[2 * i] = (byte) wave;
                        samples[2 * i + 1] = (byte) (wave >> 8);
                    }
                    clip = AudioSystem.getClip();
                    clips.put(tone, clip);
                    clip.open(new AudioFormat(rate, 16, 1, true, false), samples, 0, samples.length);
                }
                clip.stop();
                clip.setFramePosition(0);
                clip.start();
            } catch (Exception ex) {
                unavailable = true;
                clips.values().forEach(Clip::close);
            }
        });
    }

    @Override
    public void close() {
        worker.execute(() -> { clips.values().forEach(Clip::close); });
        worker.shutdown();
    }
}
