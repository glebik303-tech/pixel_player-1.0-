package com.crumbly;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.gui.screen.inventory.ContainerScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.settings.PointOfView;
import net.minecraft.util.MovementInput;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ClientHandler {
    private static final KeyBinding CRUMBLE = key("crumble", GLFW.GLFW_KEY_G);
    private static final KeyBinding SNEEZE = key("sneeze", GLFW.GLFW_KEY_H);
    private static final KeyBinding FIST = key("fist", GLFW.GLFW_KEY_R);
    private static final KeyBinding DETAIL = key("detail", GLFW.GLFW_KEY_J);
    private static final KeyBinding TOGGLE = key("toggle", GLFW.GLFW_KEY_K);

    private final Map<UUID, Body> bodies = new HashMap<>();
    private int voxel = 2;
    private boolean enabled = true;
    private PointOfView savedView;

    private static KeyBinding key(String name, int code) {
        return new KeyBinding("key.crumbly." + name, code, "key.categories.crumbly");
    }

    public static void registerKeys() {
        for (KeyBinding k : new KeyBinding[]{CRUMBLE, SNEEZE, FIST, DETAIL, TOGGLE}) {
            ClientRegistry.registerKeyBinding(k);
        }
    }

    private Body body(AbstractClientPlayerEntity player) {
        Body body = bodies.get(player.getUUID());
        if (body == null || body.player != player || body.voxel != voxel
                || body.slim != "slim".equals(player.getModelName())) {
            body = new Body(player, voxel);
            bodies.put(player.getUUID(), body);
        }
        return body;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            bodies.clear();
            savedView = null;
            return;
        }
        if (mc.isPaused()) return;

        while (TOGGLE.consumeClick()) {
            enabled = !enabled;
            bodies.clear();
            say(mc, enabled ? "message.crumbly.on" : "message.crumbly.off");
        }
        while (DETAIL.consumeClick()) {
            voxel = voxel == 2 ? 1 : 2;
            say(mc, voxel == 1 ? "message.crumbly.fine" : "message.crumbly.coarse");
        }
        if (!enabled) {
            restoreView(mc);
            return;
        }

        Body mine = body(mc.player);
        while (CRUMBLE.consumeClick()) {
            if (mine.looseShare() > 0.5F) mine.gather();
            else mine.shatter(1.0, Body.FOREVER);
        }
        while (SNEEZE.consumeClick()) mine.sneeze();
        while (FIST.consumeClick()) mine.rocketFist();

        for (AbstractClientPlayerEntity player : mc.level.players()) {
            if (!player.isSpectator()) body(player).tick();
        }

        // show your own crash from outside, then give the camera back
        float share = body(mc.player).looseShare();
        if (share > 0.8F && savedView == null && mc.options.getCameraType() == PointOfView.FIRST_PERSON) {
            savedView = mc.options.getCameraType();
            mc.options.setCameraType(PointOfView.THIRD_PERSON_BACK);
        } else if (share == 0F) {
            restoreView(mc);
        }
    }

    private void restoreView(Minecraft mc) {
        if (savedView != null) {
            mc.options.setCameraType(savedView);
            savedView = null;
        }
    }

    private static void say(Minecraft mc, String key) {
        mc.player.displayClientMessage(new TranslationTextComponent(key), true);
    }

    /** A pile of cubes cannot walk. */
    @SubscribeEvent
    public void onInput(InputUpdateEvent event) {
        Body body = bodies.get(event.getPlayer().getUUID());
        if (body == null || body.looseShare() <= 0.5F) return;
        MovementInput in = event.getMovementInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public void onHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Body body = bodies.get(mc.player.getUUID());
        if (body != null && body.looseShare() > 0.5F) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onRender(RenderPlayerEvent.Pre event) {
        if (!enabled || !(event.getPlayer() instanceof AbstractClientPlayerEntity)) return;
        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) event.getPlayer();
        if (player.isInvisible() || player.isSpectator()) return;
        // keep the normal model in the inventory preview
        if (Minecraft.getInstance().screen instanceof ContainerScreen && event.getLight() == 0xF000F0) return;
        event.setCanceled(true);
        CubeRenderer.render(body(player), event.getMatrixStack(), event.getBuffers(),
                event.getLight(), event.getPartialRenderTick());
    }
}
