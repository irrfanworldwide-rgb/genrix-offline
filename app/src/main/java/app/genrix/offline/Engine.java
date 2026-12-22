package app.genrix.offline;

public final class Engine {
    static { System.loadLibrary("genrix"); }
    private Engine() {}
    public interface Stream { void update(byte[] utf8); }
    public static native void cancel();
    public static native void reset();
    public static synchronized native void unload();
    public static synchronized native int generate(String directory, byte[] prompt,
        byte[] rgb, int width, int height, Stream output);
}
