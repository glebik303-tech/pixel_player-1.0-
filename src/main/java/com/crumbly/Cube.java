package com.crumbly;

/** One small cube. Model coordinates are in skin pixels: y up from feet, +x = player's left, +z = forward. */
public class Cube {
    public static final int HOME = 0, LOOSE = 1, RETURNING = 2;
    public static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;

    public int part;
    public float cx, cy, cz;          // center in the model
    public float sx, sy, sz;          // size in pixels
    public final float[][] uv = new float[6][];      // skin UV of each face
    public final float[][] overlay = new float[6][]; // hat / jacket layer, outer faces only

    public int state = HOME;
    public double x, y, z, px, py, pz;       // world position now and last tick
    public double vx, vy, vz;
    public float rx, rz, prx, prz, spinX, spinZ;
    public float yaw;                        // body yaw at the moment of breaking off
    public int hold;                         // ticks until it starts returning
    public int flight;                       // ticks without gravity (rocket fist)
    public int delay, progress;              // return animation
    public double fromX, fromY, fromZ;
}
