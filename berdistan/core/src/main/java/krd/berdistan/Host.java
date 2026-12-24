package krd.berdistan;

/** What the world needs from the game around it: sound, sparks, messages and screens. */
public interface Host {
    void sound(String name, double x, double y, double z, float vol, float pitch);
    void burst(double x, double y, double z, int blockId, int count, float speed);
    void puff(double x, double y, double z, int rgb, int count, float speed, float size);
    void message(String text);
    void openStation(int type, long pos);
    void shake(float amount);
}
