package zombie.core;

public final class Core {
    public static Core getInstance() { return new Core(); }
    public GameVersion getGameVersion() { return new GameVersion(); }
    public boolean getOptionTextureCompression() { return true; }
}
