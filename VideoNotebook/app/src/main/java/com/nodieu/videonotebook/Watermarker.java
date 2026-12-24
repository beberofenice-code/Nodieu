package com.nodieu.videonotebook;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Burns a watermark into a video: every picture is decoded, drawn with the mark on top, and encoded
 * again as H.264. The sound is copied over untouched. Uses only what Android has built in.
 */
public class Watermarker {
    private static final long WAIT_US = 10000;

    private final Context ctx;
    private final Uri source;
    private final Watermark mark;
    private final File out;
    private final JobProgress progress;

    private MediaExtractor videoEx, audioEx;
    private MediaCodec decoder, encoder;
    private MediaMuxer muxer;
    private boolean muxing;
    private Surface encoderSurface, decoderSurface;
    private SurfaceTexture texture;
    private HandlerThread frameThread;

    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;

    private final Object frameLock = new Object();
    private boolean frameReady;

    private int outTrack = -1, outAudio = -1;
    private MediaFormat audioFormat;
    private ByteBuffer audioBuf;
    private final MediaCodec.BufferInfo audioInfo = new MediaCodec.BufferInfo();

    public Watermarker(Context ctx, Uri source, Watermark mark, File out, JobProgress progress) {
        this.ctx = ctx;
        this.source = source;
        this.mark = mark;
        this.out = out;
        this.progress = progress;
    }

    /** Runs the whole job on the calling (background) thread. The output file is complete when it returns. */
    public void run() throws IOException {
        try {
            transcode();
        } finally {
            release();
        }
    }

    private void transcode() throws IOException {
        videoEx = new MediaExtractor();
        videoEx.setDataSource(ctx, source, null);
        int vTrack = findTrack(videoEx, "video/");
        if (vTrack < 0) throw new IOException("This file has no video in it.");
        videoEx.selectTrack(vTrack);
        MediaFormat in = videoEx.getTrackFormat(vTrack);

        audioEx = new MediaExtractor();
        audioEx.setDataSource(ctx, source, null);
        int aTrack = findTrack(audioEx, "audio/");
        if (aTrack >= 0) {
            audioFormat = audioEx.getTrackFormat(aTrack);
            String am = audioFormat.getString(MediaFormat.KEY_MIME);
            if (!"audio/mp4a-latm".equals(am) && !"audio/3gpp".equals(am) && !"audio/amr-wb".equals(am)) {
                // Better to stop than to hand back a silent video.
                throw new IOException("The sound in this video (" + am.substring(6)
                        + ") can't be kept. Convert the video to a normal MP4 first.");
            }
            audioEx.selectTrack(aTrack);
            audioBuf = ByteBuffer.allocateDirect(Math.max(256 * 1024,
                    intOf(audioFormat, MediaFormat.KEY_MAX_INPUT_SIZE, 0)));
        }

        long durationUs = in.containsKey(MediaFormat.KEY_DURATION) ? in.getLong(MediaFormat.KEY_DURATION) : 0;
        int rotation = readRotation(in);
        int srcW = in.getInteger(MediaFormat.KEY_WIDTH);
        int srcH = in.getInteger(MediaFormat.KEY_HEIGHT);
        String mime = in.getString(MediaFormat.KEY_MIME);

        openEncoder(srcW, srcH, mime, in, durationUs);
        int w = encW, h = encH;
        openGl();

        // The frames stay in their stored direction; the muxer hint turns the finished video upright.
        in.setInteger("rotation-degrees", 0);
        int transfer = intOf(in, "color-transfer", 0);
        if (Build.VERSION.SDK_INT >= 31 && (transfer == 6 || transfer == 7)) {
            in.setInteger("color-transfer-request", 3); // HDR phone video: ask for normal colors
        }
        Painter painter = new Painter(rotation, w, h);
        texture = new SurfaceTexture(painter.videoTex);
        frameThread = new HandlerThread("watermark-frames");
        frameThread.start();
        texture.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
            @Override public void onFrameAvailable(SurfaceTexture t) {
                synchronized (frameLock) {
                    frameReady = true;
                    frameLock.notifyAll();
                }
            }
        }, new Handler(frameThread.getLooper()));
        decoderSurface = new Surface(texture);
        decoder = MediaCodec.createDecoderByType(mime);
        decoder.configure(in, decoderSurface, null, 0);
        decoder.start();

        muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        muxer.setOrientationHint(rotation);

        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inputDone = false, decodeDone = false;
        while (true) {
            if (progress.isCancelled()) throw new JobProgress.Cancelled();
            if (!inputDone) {
                int i = decoder.dequeueInputBuffer(0);
                if (i >= 0) {
                    int n = videoEx.readSampleData(decoder.getInputBuffer(i), 0);
                    if (n < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    } else {
                        decoder.queueInputBuffer(i, 0, n, videoEx.getSampleTime(), 0);
                        videoEx.advance();
                    }
                }
            }
            if (drainEncoder(decodeDone ? WAIT_US : 0)) break;
            if (decodeDone) continue;

            int o = decoder.dequeueOutputBuffer(info, WAIT_US);
            if (o < 0) continue;
            boolean draw = info.size > 0;
            decoder.releaseOutputBuffer(o, draw);
            if (draw) {
                awaitFrame();
                texture.updateTexImage();
                painter.draw(texture);
                EGLExt.eglPresentationTimeANDROID(display, eglSurface, info.presentationTimeUs * 1000);
                if (!EGL14.eglSwapBuffers(display, eglSurface)) throw new IOException("Drawing the video failed.");
                if (durationUs > 0) {
                    progress.onProgress((int) Math.min(99, info.presentationTimeUs * 100 / durationUs), null);
                }
            }
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                encoder.signalEndOfInputStream();
                decodeDone = true;
            }
        }
        if (!muxing) throw new IOException("No pictures could be read from this video.");
        copyAudio(Long.MAX_VALUE);
        muxer.stop(); // writes the index; without it the file can't be played
        muxing = false;
    }

    // ---------------------------------------------------------------- encoder and muxer

    private int encW, encH;

    private void openEncoder(int srcW, int srcH, String srcMime, MediaFormat in, long durationUs) throws IOException {
        encoder = MediaCodec.createEncoderByType("video/avc");
        MediaCodecInfo.VideoCapabilities caps = encoder.getCodecInfo()
                .getCapabilitiesForType("video/avc").getVideoCapabilities();
        int alignW = Math.max(2, caps.getWidthAlignment());
        int alignH = Math.max(2, caps.getHeightAlignment());
        encW = Math.max(alignW, srcW / alignW * alignW);
        encH = Math.max(alignH, srcH / alignH * alignH);
        // If the phone can't encode this size (some can't do 4K), step down until it can.
        int[] longSides = {2560, 1920, 1280, 960, 640};
        for (int k = 0; !caps.isSizeSupported(encW, encH) && k < longSides.length; k++) {
            float s = longSides[k] / (float) Math.max(srcW, srcH);
            if (s >= 1f) continue;
            encW = Math.max(alignW, Math.round(srcW * s) / alignW * alignW);
            encH = Math.max(alignH, Math.round(srcH * s) / alignH * alignH);
        }

        int fps = Math.max(1, Math.min(120, intOf(in, MediaFormat.KEY_FRAME_RATE, 30)));
        long rate = intOf(in, MediaFormat.KEY_BIT_RATE, 0);
        if (rate <= 0 && durationUs > 0) rate = fileSize() * 8L * 1000000L / durationUs;
        if (rate <= 0) rate = (long) (encW * (long) encH * fps * 0.12f);
        // Encoding twice loses a little, so give it some extra room (more for newer, tighter formats).
        rate = (long) (rate * ("video/avc".equals(srcMime) ? 1.25f : 1.7f));
        rate = Math.max(1000000L, Math.min(60000000L, rate));
        int bitrate = caps.getBitrateRange().clamp((int) rate);

        MediaFormat f = MediaFormat.createVideoFormat("video/avc", encW, encH);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        encoder.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        encoderSurface = encoder.createInputSurface();
        encoder.start();
    }

    private long fileSize() {
        android.content.res.AssetFileDescriptor fd = null;
        try {
            fd = ctx.getContentResolver().openAssetFileDescriptor(source, "r");
            return fd == null ? 0 : Math.max(0, fd.getLength());
        } catch (Exception e) {
            return 0;
        } finally {
            try { if (fd != null) fd.close(); } catch (IOException ignored) { }
        }
    }

    /** Moves finished pictures into the file. Returns true once the last one is written. */
    private boolean drainEncoder(long waitUs) throws IOException {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            int o = encoder.dequeueOutputBuffer(info, waitUs);
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) return false;
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                outTrack = muxer.addTrack(encoder.getOutputFormat());
                if (audioFormat != null) outAudio = muxer.addTrack(audioFormat);
                muxer.start();
                muxing = true;
                continue;
            }
            if (o < 0) continue;
            boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
            if (info.size > 0 && !config) {
                ByteBuffer b = encoder.getOutputBuffer(o);
                b.position(info.offset);
                b.limit(info.offset + info.size);
                copyAudio(info.presentationTimeUs);
                muxer.writeSampleData(outTrack, b, info);
            }
            encoder.releaseOutputBuffer(o, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true;
        }
    }

    /** Copies sound up to this moment, so picture and sound sit side by side in the file. */
    private void copyAudio(long untilUs) throws IOException {
        if (outAudio < 0) return;
        while (true) {
            long t = audioEx.getSampleTime();
            if (t < 0 || t > untilUs) return;
            if (progress.isCancelled()) throw new JobProgress.Cancelled();
            int n = audioEx.readSampleData(audioBuf, 0);
            if (n < 0) return;
            audioInfo.set(0, n, t, MediaCodec.BUFFER_FLAG_KEY_FRAME);
            muxer.writeSampleData(outAudio, audioBuf, audioInfo);
            audioEx.advance();
        }
    }

    private void awaitFrame() throws IOException {
        long end = System.currentTimeMillis() + 10000;
        synchronized (frameLock) {
            while (!frameReady) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) throw new IOException("The video stopped decoding.");
                try {
                    frameLock.wait(left);
                } catch (InterruptedException e) {
                    throw new JobProgress.Cancelled();
                }
            }
            frameReady = false;
        }
    }

    private int readRotation(MediaFormat in) {
        int r = intOf(in, "rotation-degrees", -1);
        if (r < 0) {
            // Android 5 doesn't put it in the track format.
            MediaMetadataRetriever m = new MediaMetadataRetriever();
            try {
                m.setDataSource(ctx, source);
                r = Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            } catch (Exception e) {
                r = 0;
            } finally {
                try { m.release(); } catch (Exception ignored) { }
            }
        }
        return ((r % 360) + 360) % 360 / 90 * 90;
    }

    private static int findTrack(MediaExtractor ex, String kind) {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            String m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith(kind)) return i;
        }
        return -1;
    }

    private static int intOf(MediaFormat f, String key, int fallback) {
        try {
            return f.containsKey(key) ? f.getInteger(key) : fallback;
        } catch (ClassCastException e) {
            return fallback;
        }
    }

    // ---------------------------------------------------------------- drawing

    private void openGl() throws IOException {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        if (!EGL14.eglInitialize(display, v, 0, v, 1)) throw new IOException("Graphics could not start.");
        int[] want = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142 /* EGL_RECORDABLE_ANDROID */, 1,
                EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] n = new int[1];
        if (!EGL14.eglChooseConfig(display, want, 0, configs, 0, 1, n, 0) || n[0] == 0) {
            throw new IOException("This phone can't draw into videos.");
        }
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], encoderSurface,
                new int[] {EGL14.EGL_NONE}, 0);
        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
            throw new IOException("Graphics could not start.");
        }
    }

    /** Draws one video picture with the mark over it. */
    private class Painter {
        private static final String VERTEX =
                "attribute vec4 aPos; attribute vec4 aTex; uniform mat4 uTex; varying vec2 vTex;\n"
                + "void main() { gl_Position = aPos; vTex = (uTex * aTex).xy; }";
        private static final String VIDEO =
                "#extension GL_OES_EGL_image_external : require\n"
                + "precision mediump float; varying vec2 vTex; uniform samplerExternalOES uImg;\n"
                + "void main() { gl_FragColor = texture2D(uImg, vTex); }";
        private static final String MARK =
                "precision mediump float; varying vec2 vTex; uniform sampler2D uImg;\n"
                + "void main() { gl_FragColor = texture2D(uImg, vTex); }";

        final int videoTex;
        private final int markTex, videoProg, markProg, w, h;
        // Corner order: top-left, bottom-left, top-right, bottom-right.
        private final FloatBuffer fullPos = floats(new float[] {-1, 1, -1, -1, 1, 1, 1, -1});
        private final FloatBuffer fullTex = floats(new float[] {0, 1, 0, 0, 1, 1, 1, 0});
        private final FloatBuffer markPos;
        private final FloatBuffer markUv = floats(new float[] {0, 0, 0, 1, 1, 0, 1, 1});
        private final float[] matrix = new float[16];
        private final float[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};

        Painter(int rotation, int w, int h) throws IOException {
            this.w = w;
            this.h = h;
            videoProg = program(VERTEX, VIDEO);
            markProg = program(VERTEX, MARK);
            int[] t = new int[2];
            GLES20.glGenTextures(2, t, 0);
            videoTex = t[0];
            markTex = t[1];
            setup(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex);
            setup(GLES20.GL_TEXTURE_2D, markTex);

            // Lay the mark out on the upright picture, then turn it to the stored direction.
            boolean side = rotation == 90 || rotation == 270;
            int upW = side ? h : w, upH = side ? w : h;
            Bitmap bmp = mark.render(ctx, upW, upH);
            if (bmp == null) throw new IOException("The watermark is empty.");
            RectF r = mark.place(upW, upH, bmp.getWidth(), bmp.getHeight());
            float[][] corners = {{r.left, r.top}, {r.left, r.bottom}, {r.right, r.top}, {r.right, r.bottom}};
            float[] pos = new float[8];
            for (int i = 0; i < 4; i++) {
                float dx = corners[i][0] / upW, dy = corners[i][1] / upH;
                float ex = dx, ey = dy;
                if (rotation == 90) { ex = dy; ey = 1 - dx; }
                else if (rotation == 180) { ex = 1 - dx; ey = 1 - dy; }
                else if (rotation == 270) { ex = 1 - dy; ey = dx; }
                pos[i * 2] = ex * 2 - 1;
                pos[i * 2 + 1] = 1 - ey * 2;
            }
            markPos = floats(pos);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
            bmp.recycle();
        }

        void draw(SurfaceTexture st) {
            GLES20.glViewport(0, 0, w, h);
            st.getTransformMatrix(matrix);
            GLES20.glDisable(GLES20.GL_BLEND);
            quad(videoProg, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex, fullPos, fullTex, matrix);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); // bitmaps are premultiplied
            quad(markProg, GLES20.GL_TEXTURE_2D, markTex, markPos, markUv, identity);
        }

        private void quad(int prog, int target, int tex, FloatBuffer pos, FloatBuffer uv, float[] m) {
            GLES20.glUseProgram(prog);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(target, tex);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uImg"), 0);
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uTex"), 1, false, m, 0);
            int p = GLES20.glGetAttribLocation(prog, "aPos"), t = GLES20.glGetAttribLocation(prog, "aTex");
            GLES20.glEnableVertexAttribArray(p);
            GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, pos);
            GLES20.glEnableVertexAttribArray(t);
            GLES20.glVertexAttribPointer(t, 2, GLES20.GL_FLOAT, false, 0, uv);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        private void setup(int target, int tex) {
            GLES20.glBindTexture(target, tex);
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        }
    }

    private static FloatBuffer floats(float[] a) {
        FloatBuffer b = ByteBuffer.allocateDirect(a.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(a).position(0);
        return b;
    }

    private static int program(String vertex, String fragment) throws IOException {
        int p = GLES20.glCreateProgram();
        String[] src = {vertex, fragment};
        int[] kind = {GLES20.GL_VERTEX_SHADER, GLES20.GL_FRAGMENT_SHADER};
        for (int i = 0; i < 2; i++) {
            int s = GLES20.glCreateShader(kind[i]);
            GLES20.glShaderSource(s, src[i]);
            GLES20.glCompileShader(s);
            GLES20.glAttachShader(p, s);
        }
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new IOException("Graphics could not start.");
        return p;
    }

    // ---------------------------------------------------------------- clean up

    private void release() {
        try { if (decoder != null) decoder.release(); } catch (Exception ignored) { }
        try { if (encoder != null) encoder.release(); } catch (Exception ignored) { }
        // After an error muxer.release() may complain about the unfinished file; it gets deleted anyway.
        try { if (muxer != null) muxer.release(); } catch (Exception ignored) { }
        if (videoEx != null) videoEx.release();
        if (audioEx != null) audioEx.release();
        if (decoderSurface != null) decoderSurface.release();
        if (texture != null) texture.release();
        if (frameThread != null) frameThread.quit();
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface);
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
            EGL14.eglReleaseThread();
            EGL14.eglTerminate(display);
        }
        if (encoderSurface != null) encoderSurface.release();
    }
}
