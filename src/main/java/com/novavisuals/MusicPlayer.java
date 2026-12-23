package com.novavisuals;

import net.minecraft.client.Minecraft;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Локальный плеер: играет .mp3, .ogg и .wav из config/novavisuals/music. Звук идёт отдельно от звуков игры. */
public final class MusicPlayer {
    public static final List<Path> tracks = new ArrayList<>();
    public static volatile int index = -1;
    public static volatile boolean playing, paused;
    public static volatile float volume = 0.7f;
    public static volatile long posMs, totalMs;
    public static volatile String error = "";
    private static volatile int gen;

    public static Path dir() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("music");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static void scan() {
        tracks.clear();
        try (Stream<Path> s = Files.list(dir())) {
            s.filter(p -> {
                String n = p.getFileName().toString().toLowerCase();
                return n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav");
            }).sorted().forEach(tracks::add);
        } catch (IOException ignored) {
        }
    }

    public static String name(int i) {
        String n = tracks.get(i).getFileName().toString();
        return n.substring(0, n.lastIndexOf('.'));
    }

    public static String current() {
        return index >= 0 && index < tracks.size() ? name(index) : "";
    }

    public static void play(int i) {
        if (tracks.isEmpty()) return;
        index = Math.floorMod(i, tracks.size());
        int g = ++gen;
        playing = true;
        paused = false;
        error = "";
        posMs = 0;
        Path path = tracks.get(index);
        Thread t = new Thread(() -> run(path, g), "nova-music");
        t.setDaemon(true);
        t.start();
    }

    public static void stop() {
        gen++;
        playing = false;
        paused = false;
    }

    public static void toggle() {
        if (!playing) play(index < 0 ? 0 : index);
        else paused = !paused;
    }

    public static void next(int d) {
        play(index < 0 ? 0 : index + d);
    }

    private static void run(Path path, int g) {
        try (SourceDataLine line = open(path, g)) {
            // всё делает open(): он же играет
        } catch (Exception e) {
            if (g == gen) {
                error = "Не удалось проиграть: " + e.getMessage();
                playing = false;
            }
        }
    }

    private static SourceDataLine open(Path path, int g) throws Exception {
        InputStream in;
        AudioFormat fmt;
        long frames;
        String n = path.getFileName().toString().toLowerCase();
        if (n.endsWith(".mp3")) {
            ByteArrayOutputStream pcm = new ByteArrayOutputStream(1 << 20);
            int rate = 44100, chans = 2;
            try (InputStream is = new BufferedInputStream(Files.newInputStream(path))) {
                javazoom.jl.decoder.Bitstream bs = new javazoom.jl.decoder.Bitstream(is);
                javazoom.jl.decoder.Decoder dec = new javazoom.jl.decoder.Decoder();
                javazoom.jl.decoder.Header h;
                boolean first = true;
                while ((h = bs.readFrame()) != null) {
                    javazoom.jl.decoder.SampleBuffer sb = (javazoom.jl.decoder.SampleBuffer) dec.decodeFrame(h, bs);
                    if (first) {
                        rate = sb.getSampleFrequency();
                        chans = sb.getChannelCount();
                        first = false;
                    }
                    short[] buf = sb.getBuffer();
                    int len = sb.getBufferLength();
                    for (int i = 0; i < len; i++) {
                        pcm.write(buf[i] & 0xFF);
                        pcm.write((buf[i] >> 8) & 0xFF);
                    }
                    bs.closeFrame();
                }
                bs.close();
            }
            byte[] out = pcm.toByteArray();
            if (out.length == 0) throw new IOException("пустой mp3");
            fmt = new AudioFormat(rate, 16, chans, true, false);
            in = new ByteArrayInputStream(out);
            frames = out.length / (2L * chans);
        } else if (n.endsWith(".ogg")) {
            byte[] raw = Files.readAllBytes(path);
            ByteBuffer buf = MemoryUtil.memAlloc(raw.length);
            buf.put(raw).flip();
            try (MemoryStack st = MemoryStack.stackPush()) {
                IntBuffer ch = st.mallocInt(1), sr = st.mallocInt(1);
                ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(buf, ch, sr);
                if (pcm == null) throw new IOException("не удалось декодировать ogg");
                int total = pcm.remaining();
                byte[] out = new byte[total * 2];
                for (int i = 0; i < total; i++) {
                    short s = pcm.get(i);
                    out[i * 2] = (byte) s;
                    out[i * 2 + 1] = (byte) (s >> 8);
                }
                LibCStdlib.free(pcm);
                fmt = new AudioFormat(sr.get(0), 16, ch.get(0), true, false);
                in = new ByteArrayInputStream(out);
                frames = total / ch.get(0);
            } finally {
                MemoryUtil.memFree(buf);
            }
        } else {
            AudioInputStream ais = AudioSystem.getAudioInputStream(path.toFile());
            AudioFormat f = ais.getFormat();
            AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.getSampleRate(), 16, f.getChannels(),
                    f.getChannels() * 2, f.getSampleRate(), false);
            if (!f.matches(target)) ais = AudioSystem.getAudioInputStream(target, ais);
            in = ais;
            fmt = target;
            frames = ais.getFrameLength();
        }
        totalMs = frames > 0 ? (long) (frames * 1000.0 / fmt.getSampleRate()) : 0;
        SourceDataLine line = AudioSystem.getSourceDataLine(fmt);
        line.open(fmt);
        line.start();
        FloatControl gain = line.isControlSupported(FloatControl.Type.MASTER_GAIN)
                ? (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN) : null;
        byte[] chunk = new byte[4096 * fmt.getFrameSize() / 2];
        boolean wasPaused = false;
        int r;
        while (g == gen && (r = in.read(chunk)) > 0) {
            while (paused && g == gen) {
                if (!wasPaused) {
                    line.stop();
                    wasPaused = true;
                }
                Thread.sleep(50);
            }
            if (wasPaused) {
                line.start();
                wasPaused = false;
            }
            if (gain != null) {
                float db = (float) (20 * Math.log10(Math.max(0.0001, volume)));
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
            line.write(chunk, 0, r);
            posMs = (long) (line.getLongFramePosition() * 1000.0 / fmt.getSampleRate());
        }
        if (g == gen) {
            line.drain();
            if (g == gen) {
                playing = false;
                if (tracks.size() > 1) next(1);
            }
        }
        return line;
    }
}
