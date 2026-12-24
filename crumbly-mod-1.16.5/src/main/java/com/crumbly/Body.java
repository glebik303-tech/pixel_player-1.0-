package com.crumbly;

import net.minecraft.block.BlockState;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.shapes.VoxelShape;
import net.minecraft.world.World;

import java.util.*;

/** All cubes of one player and everything that happens to them. */
public class Body {
    public static final int FOREVER = Integer.MAX_VALUE;
    private static final int RETURN_TICKS = 16;
    // {width, height, depth, x, y, z, u, v, overlayU, overlayV}
    private static final int[][] PARTS = {
            {8, 8, 8, -4, 24, -4, 0, 0, 32, 0},
            {8, 12, 4, -4, 12, -2, 16, 16, 16, 32},
            {4, 12, 4, -8, 12, -2, 40, 16, 40, 32},
            {4, 12, 4, 4, 12, -2, 32, 48, 48, 48},
            {4, 12, 4, -4, 0, -2, 0, 16, 0, 32},
            {4, 12, 4, 0, 0, -2, 16, 48, 0, 48}};

    public final AbstractClientPlayerEntity player;
    public final boolean slim;
    public final int voxel;
    public final List<Cube> cubes = new ArrayList<>();
    private final Random random = new Random();

    private double peakY, lastX, lastY, lastZ;
    private boolean airborne, wasDead;
    private int lastHurt, soundBudget;

    public Body(AbstractClientPlayerEntity player, int voxel) {
        this.player = player;
        this.voxel = voxel;
        this.slim = "slim".equals(player.getModelName());
        build();
        lastX = player.getX();
        lastY = peakY = player.getY();
        lastZ = player.getZ();
    }

    private void build() {
        for (int part = 0; part < PARTS.length; part++) {
            int[] p = PARTS[part];
            int w = p[0], h = p[1], d = p[2], x0 = p[3];
            if (slim && (part == Cube.RIGHT_ARM || part == Cube.LEFT_ARM)) {
                w = 3;
                if (part == Cube.RIGHT_ARM) x0 = -7;
            }
            for (int i = 0; i < w; i += voxel)
                for (int j = 0; j < h; j += voxel)
                    for (int k = 0; k < d; k += voxel) {
                        int a = Math.min(voxel, w - i), b = Math.min(voxel, h - j), c = Math.min(voxel, d - k);
                        boolean outer = i == 0 || j == 0 || k == 0 || i + a == w || j + b == h || k + c == d;
                        if (voxel == 1 && !outer) continue;
                        Cube cube = new Cube();
                        cube.part = part;
                        cube.sx = a;
                        cube.sy = b;
                        cube.sz = c;
                        cube.cx = x0 + i + a / 2F;
                        cube.cy = p[4] + j + b / 2F;
                        cube.cz = p[5] + k + c / 2F;
                        skin(cube.uv, p[6], p[7], w, h, d, i, j, k, a, b, c);
                        skin(cube.overlay, p[8], p[9], w, h, d, i, j, k, a, b, c);
                        boolean[] edge = {j + b == h, j == 0, i == 0, k + c == d, i + a == w, k == 0};
                        for (int f = 0; f < 6; f++) if (!edge[f]) cube.overlay[f] = null;
                        cubes.add(cube);
                    }
        }
    }

    // faces: 0 top, 1 bottom, 2 right (-x), 3 front (+z), 4 left (+x), 5 back (-z)
    private static void skin(float[][] uv, int u, int v, int w, int h, int d,
                             int i, int j, int k, int a, int b, int c) {
        int top = v + d + h - j - b;
        uv[0] = rect(u + d + i, v + k, a, c);
        uv[1] = rect(u + d + w + i, v + d - k - c, a, c);
        uv[2] = rect(u + k, top, c, b);
        uv[3] = rect(u + d + i, top, a, b);
        uv[4] = rect(u + d + w + d - k - c, top, c, b);
        uv[5] = rect(u + d + w + d + w - i - a, top, a, b);
    }

    private static float[] rect(int u, int v, int w, int h) {
        return new float[]{u / 64F, v / 64F, (u + w) / 64F, (v + h) / 64F};
    }

    public float looseShare() {
        int n = 0;
        for (Cube c : cubes) if (c.state != Cube.HOME) n++;
        return n / (float) cubes.size();
    }

    // ---------- breaking apart ----------

    private void release(Cube c, Pose pose, double vx, double vy, double vz, int hold) {
        if (c.state != Cube.LOOSE) {
            if (c.state == Cube.HOME) {
                double[] o = pose.home(c);
                c.x = player.getX() + o[0];
                c.y = player.getY() + o[1];
                c.z = player.getZ() + o[2];
                c.px = c.x;
                c.py = c.y;
                c.pz = c.z;
                c.yaw = pose.bodyYaw;
            }
            c.state = Cube.LOOSE;
        }
        c.vx = vx;
        c.vy = vy;
        c.vz = vz;
        c.spinX = (random.nextFloat() - 0.5F) * 60F;
        c.spinZ = (random.nextFloat() - 0.5F) * 60F;
        c.hold = hold;
        c.flight = 0;
    }

    private double jitter(double amount) {
        return (random.nextDouble() - 0.5) * 2 * amount;
    }

    public void shatter(double power, int hold) {
        Pose pose = Pose.of(player, 1F);
        for (Cube c : cubes) {
            double[] o = pose.home(c);
            // feet hit first, so lower cubes spray out the most
            double low = 1.6 - Math.min(1.4, o[1]);
            release(c, pose,
                    o[0] * 0.25 * power + jitter(0.07 * power * low),
                    random.nextDouble() * 0.16 * power,
                    o[2] * 0.25 * power + jitter(0.07 * power * low),
                    hold == FOREVER ? FOREVER : hold + random.nextInt(8));
        }
        sound(SoundEvents.WOOD_BREAK, 1F, 1.3F);
    }

    /** Knock off a handful of cubes. part = -1 means anywhere. */
    public void chip(int count, int part, double power, int hold) {
        Pose pose = Pose.of(player, 1F);
        List<Cube> pool = new ArrayList<>();
        for (Cube c : cubes) if (c.state == Cube.HOME && (part < 0 || c.part == part)) pool.add(c);
        Collections.shuffle(pool, random);
        for (int i = 0; i < Math.min(count, pool.size()); i++) {
            release(pool.get(i), pose, jitter(power), random.nextDouble() * power, jitter(power), hold + random.nextInt(15));
        }
    }

    public void sneeze() {
        Pose pose = Pose.of(player, 1F);
        double dx = player.getLookAngle().x, dy = player.getLookAngle().y, dz = player.getLookAngle().z;
        for (Cube c : cubes) {
            if (c.part != Cube.HEAD) continue;
            release(c, pose, dx * 0.3 + jitter(0.18), dy * 0.3 + 0.1 + jitter(0.15), dz * 0.3 + jitter(0.18),
                    30 + random.nextInt(15));
        }
        sound(SoundEvents.PANDA_SNEEZE, 1F, 1F);
    }

    public void rocketFist() {
        Pose pose = Pose.of(player, 1F);
        double dx = player.getLookAngle().x, dy = player.getLookAngle().y, dz = player.getLookAngle().z;
        for (Cube c : cubes) {
            if (c.part != Cube.RIGHT_ARM) continue;
            release(c, pose, dx * 0.45, dy * 0.45, dz * 0.45, 24);
            c.flight = 20;
            c.spinX = c.spinZ = 0;
        }
        sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1F, 1F);
    }

    public void gather() {
        for (Cube c : cubes) if (c.state == Cube.LOOSE) c.hold = random.nextInt(4);
    }

    // ---------- simulation, 20 times a second ----------

    public void tick() {
        soundBudget = 3;
        detectEvents();
        Pose pose = Pose.of(player, 1F);
        List<Cube> loose = new ArrayList<>();
        for (Cube c : cubes) {
            if (c.state == Cube.HOME) continue;
            c.px = c.x;
            c.py = c.y;
            c.pz = c.z;
            c.prx = c.rx;
            c.prz = c.rz;
            if (c.state == Cube.LOOSE) {
                fall(c);
                loose.add(c);
                if (c.hold != FOREVER && (--c.hold <= 0 || player.distanceToSqr(c.x, c.y, c.z) > 400)) {
                    c.state = Cube.RETURNING;
                    c.progress = 0;
                    // rebuild from the feet up
                    c.delay = (int) (c.cy * 0.7F) + random.nextInt(4);
                    c.fromX = c.x;
                    c.fromY = c.y;
                    c.fromZ = c.z;
                }
            } else {
                comeBack(c, pose);
            }
        }
        separate(loose);
        kick(loose);
    }

    private void detectEvents() {
        double x = player.getX(), y = player.getY(), z = player.getZ();
        boolean teleported = Math.abs(x - lastX) > 8 || Math.abs(z - lastZ) > 8 || Math.abs(y - lastY) > 6;
        boolean safe = player.isInWater() || player.onClimbable() || player.isPassenger()
                || player.isFallFlying() || player.abilities.flying || teleported;

        if (safe) {
            peakY = y;
            airborne = false;
        } else if (!player.isOnGround()) {
            peakY = airborne ? Math.max(peakY, y) : Math.max(lastY, y);
            airborne = true;
        } else if (airborne) {
            double height = peakY - y;
            airborne = false;
            if (height > 6) {
                shatter(Math.min(2.2, 0.6 + height / 18), 50);
            } else if (height > 2.5) {
                int legs = (int) (height * 16 / (voxel * voxel));
                chip(legs, Cube.RIGHT_LEG, 0.14, 25);
                chip(legs, Cube.LEFT_LEG, 0.14, 25);
                sound(SoundEvents.WOOD_HIT, 0.8F, 1.5F);
            }
        }
        lastX = x;
        lastY = y;
        lastZ = z;

        boolean dead = !player.isAlive();
        if (dead && !wasDead) shatter(1.6, FOREVER);
        wasDead = dead;
        if (dead) return;

        if (player.hurtTime > lastHurt) chip(48 / voxel, -1, 0.25, 25);
        lastHurt = player.hurtTime;

        if (player.isSprinting() && random.nextInt(12) == 0) chip(1, -1, 0.1, 20);
        // once in a few minutes the head cannot take it any more
        if (random.nextInt(4000) == 0 && looseShare() == 0) sneeze();
    }

    private void fall(Cube c) {
        World world = player.level;
        double half = c.sy * Pose.PIXEL / 2;
        if (c.flight > 0) {
            c.flight--;
        } else {
            FluidState fluid = world.getFluidState(new BlockPos(c.x, c.y, c.z));
            if (!fluid.isEmpty()) {
                c.vy += 0.015;          // cubes float
                c.vx *= 0.85;
                c.vy *= 0.85;
                c.vz *= 0.85;
            } else {
                c.vy -= 0.04;
            }
        }
        c.vx = clamp(c.vx);
        c.vy = clamp(c.vy);
        c.vz = clamp(c.vz);

        if (solid(c.x + c.vx + Math.signum(c.vx) * half, c.y, c.z)) c.vx *= -0.4;
        else c.x += c.vx;
        if (solid(c.x, c.y, c.z + c.vz + Math.signum(c.vz) * half)) c.vz *= -0.4;
        else c.z += c.vz;

        if (solid(c.x, c.y + c.vy + Math.signum(c.vy) * half, c.z)) {
            if (c.vy < -0.18) sound(SoundEvents.STONE_HIT, 0.25F, 1.6F + random.nextFloat() * 0.4F);
            c.vy *= -0.32;
            if (Math.abs(c.vy) < 0.06) c.vy = 0;
            c.vx *= 0.7;
            c.vz *= 0.7;
            c.spinX *= 0.6F;
            c.spinZ *= 0.6F;
            if (c.vy == 0) {            // settle flat on a side
                c.rx += (Math.round(c.rx / 90F) * 90F - c.rx) * 0.4F;
                c.rz += (Math.round(c.rz / 90F) * 90F - c.rz) * 0.4F;
            }
        } else {
            c.y += c.vy;
        }
        c.rx += c.spinX;
        c.rz += c.spinZ;
    }

    private static double clamp(double v) {
        return Math.max(-0.45, Math.min(0.45, v));
    }

    private boolean solid(double x, double y, double z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = player.level.getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(player.level, pos);
        if (shape.isEmpty()) return false;
        for (AxisAlignedBB box : shape.toAabbs()) {
            if (box.contains(x - pos.getX(), y - pos.getY(), z - pos.getZ())) return true;
        }
        return false;
    }

    /** Cubes push each other apart, so they form a heap instead of sinking into one another. */
    private void separate(List<Cube> loose) {
        double size = voxel * Pose.PIXEL;
        Map<BlockPos, List<Cube>> grid = new HashMap<>();
        for (Cube c : loose) {
            if (c.flight > 0) continue;
            int gx = (int) Math.floor(c.x / size), gy = (int) Math.floor(c.y / size), gz = (int) Math.floor(c.z / size);
            for (int i = -1; i <= 1; i++)
                for (int j = -1; j <= 1; j++)
                    for (int k = -1; k <= 1; k++) {
                        List<Cube> near = grid.get(new BlockPos(gx + i, gy + j, gz + k));
                        if (near != null) for (Cube o : near) push(c, o, size);
                    }
            grid.computeIfAbsent(new BlockPos(gx, gy, gz), key -> new ArrayList<>()).add(c);
        }
    }

    private void push(Cube a, Cube b, double size) {
        double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist >= size || dist < 1.0E-4) return;
        double k = (size - dist) / dist * 0.35;
        shift(a, dx * k, dy * k, dz * k);
        shift(b, -dx * k, -dy * k, -dz * k);
    }

    private void shift(Cube c, double dx, double dy, double dz) {
        if (solid(c.x + dx, c.y + dy - c.sy * Pose.PIXEL / 2, c.z + dz)) return;
        c.x += dx;
        c.y += dy;
        c.z += dz;
    }

    /** Mobs and other players can kick the pile around. */
    private void kick(List<Cube> loose) {
        if (loose.isEmpty()) return;
        List<LivingEntity> others = player.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5));
        for (LivingEntity e : others) {
            if (e == player) continue;
            AxisAlignedBB box = e.getBoundingBox().inflate(0.1);
            for (Cube c : loose) {
                if (!box.contains(c.x, c.y, c.z)) continue;
                c.vx = (c.x - e.getX()) * 0.35 + jitter(0.05);
                c.vy = 0.12 + random.nextDouble() * 0.1;
                c.vz = (c.z - e.getZ()) * 0.35 + jitter(0.05);
                c.spinX = c.spinZ = 30F;
            }
        }
    }

    private void comeBack(Cube c, Pose pose) {
        if (c.delay > 0) {
            c.delay--;
            return;
        }
        float t = ++c.progress / (float) RETURN_TICKS;
        if (t >= 1F) {
            c.state = Cube.HOME;
            c.rx = c.rz = 0;
            sound(SoundEvents.ITEM_PICKUP, 0.15F, 1.2F + random.nextFloat() * 0.6F);
            return;
        }
        double e = ease(t);
        double[] o = pose.home(c);
        c.x = c.fromX + (player.getX() + o[0] - c.fromX) * e;
        c.y = c.fromY + (player.getY() + o[1] - c.fromY) * e + Math.sin(Math.PI * t) * 0.5;
        c.z = c.fromZ + (player.getZ() + o[2] - c.fromZ) * e;
    }

    public static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    public static float returnShare(Cube c, float pt) {
        if (c.state != Cube.RETURNING || c.delay > 0) return 0F;
        return ease(Math.min(1F, (c.progress + pt) / RETURN_TICKS));
    }

    private void sound(SoundEvent event, float volume, float pitch) {
        if (soundBudget-- <= 0) return;
        player.level.playLocalSound(player.getX(), player.getY(), player.getZ(), event,
                SoundCategory.PLAYERS, volume, pitch, false);
    }
}
