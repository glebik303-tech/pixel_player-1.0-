package com.crumbly;

import net.minecraft.client.entity.player.AbstractClientPlayerEntity;

/** Walking, looking, sneaking and hitting, so the cube body moves like a normal player. */
public class Pose {
    public static final float PIXEL = 0.9375F / 16F;

    public float bodyYaw, crouch;
    public final float[] rotX = new float[6];
    public float headYaw;

    private static float angle(float t, float a, float b) {
        float d = ((b - a) % 360F + 540F) % 360F - 180F;
        return a + d * t;
    }

    public static float lerpAngle(float t, float a, float b) {
        return angle(t, a, b);
    }

    public static Pose of(AbstractClientPlayerEntity p, float pt) {
        Pose pose = new Pose();
        pose.bodyYaw = angle(pt, p.yBodyRotO, p.yBodyRot);
        float head = angle(pt, p.yHeadRotO, p.yHeadRot);
        pose.headYaw = angle(1F, pose.bodyYaw, head) - pose.bodyYaw;
        pose.crouch = p.isCrouching() ? 28F : 0F;

        float amount = Math.min(1F, p.animationSpeedOld + (p.animationSpeed - p.animationSpeedOld) * pt);
        float swing = p.animationPosition - p.animationSpeed * (1F - pt);
        float wave = (float) Math.cos(swing * 0.6662F) * amount;
        float hit = (float) Math.sin(Math.sqrt(p.getAttackAnim(pt)) * Math.PI);

        pose.rotX[Cube.HEAD] = p.xRotO + (p.xRot - p.xRotO) * pt - pose.crouch;
        pose.rotX[Cube.RIGHT_ARM] = -wave * 55F - hit * 80F;
        pose.rotX[Cube.LEFT_ARM] = wave * 55F;
        pose.rotX[Cube.RIGHT_LEG] = wave * 75F;
        pose.rotX[Cube.LEFT_LEG] = -wave * 75F;
        return pose;
    }

    /** Where the cube belongs, as an offset in blocks from the player's feet in world axes. */
    public double[] home(Cube c) {
        double pivotX = 0, pivotY = 24;
        if (c.part == Cube.RIGHT_ARM) { pivotX = -5; pivotY = 22; }
        if (c.part == Cube.LEFT_ARM) { pivotX = 5; pivotY = 22; }
        if (c.part == Cube.RIGHT_LEG || c.part == Cube.LEFT_LEG) pivotY = 12;

        double[] v = {c.cx - pivotX, c.cy - pivotY, c.cz};
        if (c.part != Cube.BODY) rotateX(v, rotX[c.part]);
        if (c.part == Cube.HEAD) rotateY(v, -headYaw);
        v[0] += pivotX;
        v[1] += pivotY;
        if (c.part < Cube.RIGHT_LEG && crouch != 0F) {
            v[1] -= 12;
            rotateX(v, crouch);
            v[1] += 12;
        }
        rotateY(v, -bodyYaw);
        v[0] *= PIXEL;
        v[1] *= PIXEL;
        v[2] *= PIXEL;
        return v;
    }

    private static void rotateX(double[] v, float deg) {
        double a = Math.toRadians(deg), s = Math.sin(a), c = Math.cos(a);
        double y = v[1] * c - v[2] * s, z = v[1] * s + v[2] * c;
        v[1] = y;
        v[2] = z;
    }

    private static void rotateY(double[] v, float deg) {
        double a = Math.toRadians(deg), s = Math.sin(a), c = Math.cos(a);
        double x = v[0] * c + v[2] * s, z = -v[0] * s + v[2] * c;
        v[0] = x;
        v[2] = z;
    }
}
