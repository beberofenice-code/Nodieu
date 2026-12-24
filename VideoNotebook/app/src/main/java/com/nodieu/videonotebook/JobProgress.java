package com.nodieu.videonotebook;

/** Lets a long job report how far it is, and stop when the person taps Cancel. */
public interface JobProgress {
    /** @param percent 0 to 100, or -1 when the total is not known */
    void onProgress(int percent, String detail);

    boolean isCancelled();

    /** Thrown inside a job when it was cancelled. */
    class Cancelled extends java.io.IOException {
        private static final long serialVersionUID = 1L;
        public Cancelled() { super("Cancelled"); }
    }
}
