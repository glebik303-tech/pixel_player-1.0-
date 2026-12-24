package com.crumbly;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Matrix3f;
import net.minecraft.util.math.vector.Matrix4f;
import net.minecraft.util.math.vector.Vector3f;

public class CubeRenderer {
    // corners of each face as signs, in order: top-left, bottom-left, bottom-right, top-right of the texture
    private static final int[][][] FACES = {
            {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}},
            {{-1, -1, 1}, {-1, -1, -1}, {1, -1, -1}, {1, -1, 1}},
            {{-1, 1, -1}, {-1, -1, -1}, {-1, -1, 1}, {-1, 1, 1}},
            {{-1, 1, 1}, {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}},
            {{1, 1, 1}, {1, -1, 1}, {1, -1, -1}, {1, 1, -1}},
            {{1, 1, -1}, {1, -1, -1}, {-1, -1, -1}, {-1, 1, -1}}};
    private static final int[][] NORMALS = {{0, 1, 0}, {0, -1, 0}, {-1, 0, 0}, {0, 0, 1}, {1, 0, 0}, {0, 0, -1}};

    public static void render(Body body, MatrixStack ms, IRenderTypeBuffer buffers, int light, float pt) {
        net.minecraft.client.entity.player.AbstractClientPlayerEntity p = body.player;
        IVertexBuilder out = buffers.getBuffer(RenderType.entityCutoutNoCull(p.getSkinTextureLocation()));
        Pose pose = Pose.of(p, pt);
        // the point the game has already moved the matrix to
        double ox = p.xOld + (p.getX() - p.xOld) * pt;
        double oy = p.yOld + (p.getY() - p.yOld) * pt - (p.isCrouching() ? 0.125 : 0);
        double oz = p.zOld + (p.getZ() - p.zOld) * pt;
        double feet = p.isCrouching() ? 0.125 : 0;
        int overlay = p.hurtTime > 0 ? OverlayTexture.pack(0F, true) : OverlayTexture.NO_OVERLAY;

        for (Cube c : body.cubes) {
            ms.pushPose();
            int cubeLight = light;
            float back = 1F, yaw = pose.bodyYaw, rx = 0, rz = 0;
            if (c.state == Cube.HOME) {
                double[] o = pose.home(c);
                ms.translate(o[0], o[1] + feet, o[2]);
            } else {
                double x = c.px + (c.x - c.px) * pt;
                double y = c.py + (c.y - c.py) * pt;
                double z = c.pz + (c.z - c.pz) * pt;
                ms.translate(x - ox, y - oy, z - oz);
                back = Body.returnShare(c, pt);
                yaw = Pose.lerpAngle(back, c.yaw, pose.bodyYaw);
                rx = Pose.lerpAngle(back, c.prx + (c.rx - c.prx) * pt, 0);
                rz = Pose.lerpAngle(back, c.prz + (c.rz - c.prz) * pt, 0);
                cubeLight = WorldRenderer.getLightColor(p.level, new BlockPos(x, y + 0.1, z));
            }
            ms.mulPose(Vector3f.YP.rotationDegrees(-yaw));
            if (c.part < Cube.RIGHT_LEG) ms.mulPose(Vector3f.XP.rotationDegrees(pose.crouch * back));
            if (c.part == Cube.HEAD) ms.mulPose(Vector3f.YP.rotationDegrees(-pose.headYaw * back));
            if (c.part != Cube.BODY) ms.mulPose(Vector3f.XP.rotationDegrees(pose.rotX[c.part] * back));
            ms.mulPose(Vector3f.XP.rotationDegrees(rx));
            ms.mulPose(Vector3f.ZP.rotationDegrees(rz));

            box(ms, out, c, c.uv, 0F, cubeLight, overlay);
            box(ms, out, c, c.overlay, 0.25F, cubeLight, overlay);
            ms.popPose();
        }
    }

    private static void box(MatrixStack ms, IVertexBuilder out, Cube c, float[][] uv,
                            float grow, int light, int overlay) {
        Matrix4f pose = ms.last().pose();
        Matrix3f normal = ms.last().normal();
        float hx = (c.sx / 2F + grow) * Pose.PIXEL;
        float hy = (c.sy / 2F + grow) * Pose.PIXEL;
        float hz = (c.sz / 2F + grow) * Pose.PIXEL;
        for (int f = 0; f < 6; f++) {
            float[] r = uv[f];
            if (r == null) continue;
            for (int i = 0; i < 4; i++) {
                int[] s = FACES[f][i];
                out.vertex(pose, s[0] * hx, s[1] * hy, s[2] * hz)
                        .color(255, 255, 255, 255)
                        .uv(i < 2 ? r[0] : r[2], i == 0 || i == 3 ? r[1] : r[3])
                        .overlayCoords(overlay)
                        .uv2(light)
                        .normal(normal, NORMALS[f][0], NORMALS[f][1], NORMALS[f][2])
                        .endVertex();
            }
        }
    }
}
