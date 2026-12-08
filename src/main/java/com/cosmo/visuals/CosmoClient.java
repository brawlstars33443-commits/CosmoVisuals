package com.cosmo.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class CosmoClient implements ClientModInitializer {

    public static boolean sakuraTheme = false;

    // Визуалы и HUD
    public static boolean watermarkEnabled = true;
    public static boolean targetHudEnabled = true;
    public static boolean targetEspEnabled = true;
    public static boolean trailsEnabled = true;
    public static boolean hitParticlesEnabled = true;
    public static boolean jumpCirclesEnabled = true;
    public static boolean fullbrightEnabled = false;

    // 3D-эффекты и объемные аксессуары скина
    public static boolean catEarsEnabled = true;
    public static boolean cyberVisorEnabled = false;
    public static boolean backpackEnabled = false;
    public static boolean cosmoWingsEnabled = true;
    public static boolean saturnRingEnabled = true;
    public static boolean chinaHatEnabled = false;
    public static boolean angelHaloEnabled = false;

    private static KeyBinding menuKey;
    private static LivingEntity lastTarget = null;
    private static int targetTimer = 0;
    private static boolean wasOnGround = true;

    public static class CustomParticle {
        double x, y, z, vx, vy, vz;
        float size, rot, rotSpeed;
        int age, maxAge;
        boolean isSakura;

        public CustomParticle(double x, double y, double z, double vx, double vy, double vz, float size, int maxAge, boolean isSakura) {
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.size = size; this.maxAge = maxAge;
            this.isSakura = isSakura;
            this.rot = (float) (Math.random() * 360.0);
            this.rotSpeed = (float) ((Math.random() - 0.5) * 14.0);
        }
    }

    public static class JumpWave {
        double x, y, z;
        int age, maxAge;
        boolean isSakura;

        public JumpWave(double x, double y, double z, boolean isSakura) {
            this.x = x; this.y = y; this.z = z;
            this.age = 0; this.maxAge = 28;
            this.isSakura = isSakura;
        }
    }

    private static final List<CustomParticle> customParticles = new ArrayList<>();
    private static final List<JumpWave> jumpWaves = new ArrayList<>();

    public static int c1R() { return sakuraTheme ? 255 : 138; }
    public static int c1G() { return sakuraTheme ? 105 : 43; }
    public static int c1B() { return sakuraTheme ? 180 : 226; }

    public static int c2R() { return sakuraTheme ? 255 : 20; }
    public static int c2G() { return sakuraTheme ? 183 : 110; }
    public static int c2B() { return sakuraTheme ? 213 : 255; }

    public static int hexColor1() { return sakuraTheme ? 0xFFFF69B4 : 0xFF8A2BE2; }
    public static int hexColor2() { return sakuraTheme ? 0xFFFFB7D5 : 0xFF146EFF; }
    public static int hexBg() { return sakuraTheme ? 0xCC240B18 : 0xCC090A1F; }

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cosmo.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.cosmo.visuals"
        ));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient && entity instanceof LivingEntity target) {
                lastTarget = target;
                targetTimer = 80;
                if (hitParticlesEnabled) {
                    for (int i = 0; i < 14; i++) {
                        double a = Math.random() * Math.PI * 2;
                        double speed = 0.06 + Math.random() * 0.12;
                        double vy = 0.04 + Math.random() * 0.10;
                        customParticles.add(new CustomParticle(
                                target.getX(), target.getY() + target.getHeight() * 0.55, target.getZ(),
                                Math.cos(a) * speed, vy, Math.sin(a) * speed,
                                0.14f, 26, sakuraTheme
                        ));
                    }
                }
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) return;

            while (menuKey.wasPressed()) {
                client.setScreen(new CosmoClickGui());
            }

            if (fullbrightEnabled) {
                client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false));
            } else if (client.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                StatusEffectInstance effect = client.player.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (effect != null && !effect.shouldShowParticles()) {
                    client.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
            }

            if (trailsEnabled && (Math.abs(client.player.getVelocity().x) > 0.01 || Math.abs(client.player.getVelocity().z) > 0.01)) {
                customParticles.add(new CustomParticle(
                        client.player.getX() + (Math.random() - 0.5) * 0.35,
                        client.player.getY() + 0.15 + Math.random() * 0.25,
                        client.player.getZ() + (Math.random() - 0.5) * 0.35,
                        (Math.random() - 0.5) * 0.02,
                        sakuraTheme ? -0.01 : 0.015,
                        (Math.random() - 0.5) * 0.02,
                        0.11f, 30, sakuraTheme
                ));
            }

            boolean onGround = client.player.isOnGround();
            if (jumpCirclesEnabled && wasOnGround && !onGround && client.player.getVelocity().y > 0) {
                jumpWaves.add(new JumpWave(client.player.getX(), client.player.getY() + 0.03, client.player.getZ(), sakuraTheme));
            }
            wasOnGround = onGround;

            Iterator<CustomParticle> it = customParticles.iterator();
            while (it.hasNext()) {
                CustomParticle p = it.next();
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                p.vx *= 0.94; p.vz *= 0.94;
                if (p.isSakura) p.vy -= 0.002;
                p.rot += p.rotSpeed;
                p.age++;
                if (p.age >= p.maxAge) it.remove();
            }

            Iterator<JumpWave> wIt = jumpWaves.iterator();
            while (wIt.hasNext()) {
                JumpWave w = wIt.next();
                w.age++;
                if (w.age >= w.maxAge) wIt.remove();
            }

            if (client.targetedEntity instanceof LivingEntity living && living.isAlive()) {
                lastTarget = living;
                targetTimer = 60;
            } else if (targetTimer > 0) {
                targetTimer--;
                if (targetTimer == 0) lastTarget = null;
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(this::onWorldRender);
        HudRenderCallback.EVENT.register(this::onHudRender);
    }
    private static void drawVoxelBox(BufferBuilder buf, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, int r, int g, int b, int a) {
        // Низ и верх
        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y1, z2).color(r, g, b, a);
        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y1, z2).color(r, g, b, a); buf.vertex(m, x1, y1, z2).color(r, g, b, a);

        buf.vertex(m, x1, y2, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a); buf.vertex(m, x2, y2, z1).color(r, g, b, a);
        buf.vertex(m, x1, y2, z1).color(r, g, b, a); buf.vertex(m, x1, y2, z2).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a);

        // Передняя и задняя стенки
        buf.vertex(m, x1, y1, z2).color(r, g, b, a); buf.vertex(m, x2, y1, z2).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a);
        buf.vertex(m, x1, y1, z2).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a); buf.vertex(m, x1, y2, z2).color(r, g, b, a);

        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z1).color(r, g, b, a); buf.vertex(m, x2, y1, z1).color(r, g, b, a);
        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x1, y2, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z1).color(r, g, b, a);

        // Левая и правая стенки
        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x1, y1, z2).color(r, g, b, a); buf.vertex(m, x1, y2, z2).color(r, g, b, a);
        buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x1, y2, z2).color(r, g, b, a); buf.vertex(m, x1, y2, z1).color(r, g, b, a);

        buf.vertex(m, x2, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a); buf.vertex(m, x2, y1, z2).color(r, g, b, a);
        buf.vertex(m, x2, y1, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z1).color(r, g, b, a); buf.vertex(m, x2, y2, z2).color(r, g, b, a);
    }

    private void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) return;

        Vec3d cameraPos = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);
        long now = System.currentTimeMillis();
        int r1 = c1R(), g1 = c1G(), b1 = c1B();
        int r2 = c2R(), g2 = c2G(), b2 = c2B();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.gl.ShaderProgramKeys.POSITION_COLOR);
        Tessellator tessellator = Tessellator.getInstance();

        // Кастомные 3D-частицы (Звезды Космоса / Лепестки Сакуры)
        for (CustomParticle p : customParticles) {
            float progress = (float) p.age / p.maxAge;
            int alpha = (int) ((1.0f - progress) * 235);
            float scale = p.size * (1.0f - progress * 0.35f);

            matrices.push();
            matrices.translate(p.x - cameraPos.x, p.y - cameraPos.y, p.z - cameraPos.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(p.rot));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(p.rot * 0.7f));

            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();

            if (p.isSakura) {
                buf.vertex(m, 0.0f, 0.0f, 0.0f).color(255, 200, 225, alpha);
                buf.vertex(m, 0.0f, scale * 1.4f, 0.0f).color(255, 105, 180, alpha);
                buf.vertex(m, scale * 0.9f, scale * 0.4f, scale * 0.2f).color(255, 145, 205, alpha);
                buf.vertex(m, 0.0f, -scale * 0.8f, 0.0f).color(255, 80, 160, alpha);
                buf.vertex(m, -scale * 0.9f, scale * 0.4f, -scale * 0.2f).color(255, 145, 205, alpha);
                buf.vertex(m, 0.0f, scale * 1.4f, 0.0f).color(255, 105, 180, alpha);
            } else {
                buf.vertex(m, 0.0f, 0.0f, 0.0f).color(220, 245, 255, alpha);
                buf.vertex(m, 0.0f, scale * 1.5f, 0.0f).color(138, 43, 226, alpha);
                buf.vertex(m, scale * 0.4f, scale * 0.4f, 0.0f).color(20, 110, 255, alpha);
                buf.vertex(m, scale * 1.5f, 0.0f, 0.0f).color(0, 229, 255, alpha);
                buf.vertex(m, scale * 0.4f, -scale * 0.4f, 0.0f).color(20, 110, 255, alpha);
                buf.vertex(m, 0.0f, -scale * 1.5f, 0.0f).color(138, 43, 226, alpha);
                buf.vertex(m, -scale * 0.4f, -scale * 0.4f, 0.0f).color(20, 110, 255, alpha);
                buf.vertex(m, -scale * 1.5f, 0.0f, 0.0f).color(0, 229, 255, alpha);
                buf.vertex(m, -scale * 0.4f, scale * 0.4f, 0.0f).color(20, 110, 255, alpha);
                buf.vertex(m, 0.0f, scale * 1.5f, 0.0f).color(138, 43, 226, alpha);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        // Гладкое 3D-кольцо при прыжке
        for (JumpWave w : jumpWaves) {
            float progress = (float) w.age / w.maxAge;
            float rOuter = 0.25f + progress * 1.35f;
            float rInner = Math.max(0.05f, rOuter - 0.16f);
            int alpha = (int) ((1.0f - progress) * 210);

            matrices.push();
            matrices.translate(w.x - cameraPos.x, w.y - cameraPos.y, w.z - cameraPos.z);
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            for (int i = 0; i <= 48; i++) {
                double a = (Math.PI * 2 * i) / 48;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                buf.vertex(m, c * rInner, 0.0f, s * rInner).color(r2, g2, b2, 20);
                buf.vertex(m, c * rOuter, 0.02f, s * rOuter).color(r1, g1, b1, alpha);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        // Метка на цели (Target ESP) при ударе или наведении
        if (targetEspEnabled && lastTarget != null && lastTarget.isAlive()) {
            double tx = MathHelper.lerp(tickDelta, lastTarget.prevX, lastTarget.getX()) - cameraPos.x;
            double ty = MathHelper.lerp(tickDelta, lastTarget.prevY, lastTarget.getY()) - cameraPos.y;
            double tz = MathHelper.lerp(tickDelta, lastTarget.prevZ, lastTarget.getZ()) - cameraPos.z;
            float wave = (float) ((Math.sin(now / 280.0) + 1.0) * 0.5);
            double ringY = ty + 0.1 + wave * (lastTarget.getHeight() - 0.15);
            float rad = lastTarget.getWidth() * 0.78f + 0.15f;

            matrices.push();
            matrices.translate(tx, ringY, tz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 3000L) / 3000.0f * 360.0f));
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            for (int i = 0; i <= 40; i++) {
                double a = (Math.PI * 2 * i) / 40;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                buf.vertex(m, c * (rad - 0.08f), 0.0f, s * (rad - 0.08f)).color(r2, g2, b2, 210);
                buf.vertex(m, c * (rad + 0.04f), 0.06f, s * (rad + 0.04f)).color(r1, g1, b1, 230);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }
        if (!client.options.getPerspective().isFirstPerson()) {
            double px = MathHelper.lerp(tickDelta, client.player.prevX, client.player.getX()) - cameraPos.x;
            double py = MathHelper.lerp(tickDelta, client.player.prevY, client.player.getY()) - cameraPos.y;
            double pz = MathHelper.lerp(tickDelta, client.player.prevZ, client.player.getZ()) - cameraPos.z;
            float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, client.player.prevBodyYaw, client.player.bodyYaw);
            float headYaw = MathHelper.lerpAngleDegrees(tickDelta, client.player.prevHeadYaw, client.player.headYaw);
            float headPitch = MathHelper.lerp(tickDelta, client.player.prevPitch, client.player.getPitch());
            double eyeH = client.player.getEyeHeight(client.player.getPose());
            double headTop = eyeH + 0.25;

            // Объемные 3D-ушки (поворачиваются вместе с головой)
            if (catEarsEnabled) {
                matrices.push();
                matrices.translate(px, py + eyeH, pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-headYaw));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(headPitch));

                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                for (int side : new int[]{-1, 1}) {
                    float x1 = side * 0.10f;
                    float x2 = side * 0.24f;
                    float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
                    // Внешний объемный куб уха
                    drawVoxelBox(buf, m, minX, 0.24f, -0.05f, maxX, 0.38f, 0.05f, r1, g1, b1, 240);
                    // Внутренняя светящаяся вставка
                    drawVoxelBox(buf, m, minX + 0.03f, 0.25f, 0.04f, maxX - 0.03f, 0.34f, 0.06f, r2, g2, b2, 250);
                }
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }

            // Объемные 3D-кибер-очки / визор на глазах
            if (cyberVisorEnabled) {
                matrices.push();
                matrices.translate(px, py + eyeH, pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-headYaw));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(headPitch));

                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                // Передняя линза и дужки по бокам головы
                drawVoxelBox(buf, m, -0.26f, -0.04f, 0.23f, 0.26f, 0.05f, 0.28f, r2, g2, b2, 210);
                drawVoxelBox(buf, m, -0.27f, -0.02f, -0.10f, -0.24f, 0.02f, 0.26f, r1, g1, b1, 230);
                drawVoxelBox(buf, m, 0.24f, -0.02f, -0.10f, 0.27f, 0.02f, 0.26f, r1, g1, b1, 230);
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }

            // Объемный 3D-рюкзак на спине
            if (backpackEnabled) {
                matrices.push();
                matrices.translate(px, py + client.player.getHeight() * 0.45, pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                // Основной корпус рюкзака
                drawVoxelBox(buf, m, -0.20f, 0.0f, -0.28f, 0.20f, 0.52f, -0.13f, r1, g1, b1, 235);
                // Верхний клапан и светящиеся турбины/карманы
                drawVoxelBox(buf, m, -0.21f, 0.40f, -0.29f, 0.21f, 0.53f, -0.13f, r2, g2, b2, 245);
                drawVoxelBox(buf, m, -0.15f, 0.06f, -0.31f, 0.15f, 0.26f, -0.28f, r2, g2, b2, 245);
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }

            // Детализированные многослойные 3D-крылья 2.0
            if (cosmoWingsEnabled) {
                matrices.push();
                matrices.translate(px, py + client.player.getHeight() * 0.68, pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));
                float flap = (float) Math.sin(now / 260.0) * 18.0f + 22.0f;

                for (int side : new int[]{-1, 1}) {
                    matrices.push();
                    matrices.translate(side * 0.12f, 0.0f, -0.16f);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * flap));

                    // Основной внешний слой крыла
                    BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
                    Matrix4f m = matrices.peek().getPositionMatrix();
                    buf.vertex(m, 0.0f, 0.08f, 0.0f).color(r1, g1, b1, 225);
                    buf.vertex(m, side * 0.85f, 0.52f, -0.16f).color(r2, g2, b2, 185);
                    buf.vertex(m, side * 1.08f, 0.18f, -0.24f).color(r1, g1, b1, 175);
                    buf.vertex(m, side * 0.82f, -0.22f, -0.18f).color(r2, g2, b2, 165);
                    buf.vertex(m, side * 0.48f, -0.52f, -0.10f).color(r1, g1, b1, 175);
                    buf.vertex(m, side * 0.16f, -0.45f, -0.04f).color(r2, g2, b2, 195);
                    BufferRenderer.drawWithGlobalProgram(buf.end());

                    // Внутренний яркий слой «перьев»
                    BufferBuilder inner = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
                    inner.vertex(m, 0.0f, 0.05f, 0.01f).color(255, 255, 255, 210);
                    inner.vertex(m, side * 0.55f, 0.34f, -0.09f).color(r2, g2, b2, 220);
                    inner.vertex(m, side * 0.70f, 0.06f, -0.14f).color(r1, g1, b1, 210);
                    inner.vertex(m, side * 0.45f, -0.26f, -0.08f).color(r2, g2, b2, 200);
                    inner.vertex(m, side * 0.14f, -0.28f, -0.02f).color(r1, g1, b1, 210);
                    BufferRenderer.drawWithGlobalProgram(inner.end());

                    matrices.pop();
                }
                matrices.pop();
            }

            // Кольцо Сатурна
            if (saturnRingEnabled) {
                matrices.push();
                matrices.translate(px, py + client.player.getHeight() * 0.55, pz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 6000L) / 6000.0f * 360.0f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(22.0f));
                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                for (int i = 0; i <= 48; i++) {
                    double a = (Math.PI * 2 * i) / 48;
                    float c = (float) Math.cos(a), s = (float) Math.sin(a);
                    buf.vertex(m, c * 0.72f, 0.0f, s * 0.72f).color(r2, g2, b2, 45);
                    buf.vertex(m, c * 0.96f, 0.0f, s * 0.96f).color(r1, g1, b1, 200);
                }
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }

            // China Hat
            if (chinaHatEnabled) {
                matrices.push();
                matrices.translate(px, py + headTop, pz);
                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                buf.vertex(m, 0.0f, 0.34f, 0.0f).color(r1, g1, b1, 215);
                for (int i = 0; i <= 32; i++) {
                    double a = (Math.PI * 2 * i) / 32;
                    boolean alt = (i % 2 == 0);
                    buf.vertex(m, (float) Math.cos(a) * 0.56f, 0.0f, (float) Math.sin(a) * 0.56f)
                            .color(alt ? r2 : r1, alt ? g2 : g1, alt ? b2 : b1, 165);
                }
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }

            // Нимб (Angel Halo)
            if (angelHaloEnabled) {
                matrices.push();
                float bob = (float) Math.sin(now / 400.0) * 0.03f;
                matrices.translate(px, py + headTop + 0.16 + bob, pz);
                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                for (int i = 0; i <= 36; i++) {
                    double a = (Math.PI * 2 * i) / 36;
                    float c = (float) Math.cos(a), s = (float) Math.sin(a);
                    buf.vertex(m, c * 0.28f, 0.0f, s * 0.28f).color(r2, g2, b2, 130);
                    buf.vertex(m, c * 0.36f, 0.02f, s * 0.36f).color(r1, g1, b1, 225);
                }
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
        private void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();

        if (watermarkEnabled) {
            int fps = client.getCurrentFps();
            int bx = (int) client.player.getX();
            int by = (int) client.player.getY();
            int bz = (int) client.player.getZ();
            String title = sakuraTheme ? "§d§lSAKURA §7| §f" : "§5§lCOSMO §7| §9";
            String text = title + fps + " FPS §7| §f" + bx + " " + by + " " + bz;
            int width = client.textRenderer.getWidth(text) + 16;
            int x = (screenW - width) / 2;
            int y = 6;

            context.fill(x, y, x + width, y + 17, hexBg());
            context.fill(x, y, x + width / 2, y + 2, hexColor1());
            context.fill(x + width / 2, y, x + width, y + 2, hexColor2());
            context.drawTextWithShadow(client.textRenderer, Text.literal(text), x + 8, y + 5, 0xFFFFFF);
        }

        if (targetHudEnabled && lastTarget != null && lastTarget.isAlive()) {
            int x = screenW / 2 + 16;
            int y = screenH / 2 + 12;
            int boxW = 136;
            int boxH = 42;

            float hp = lastTarget.getHealth();
            float maxHp = lastTarget.getMaxHealth();
            float ratio = Math.min(1.0f, Math.max(0.0f, hp / maxHp));
            double dist = client.player.distanceTo(lastTarget);
            int armor = lastTarget.getArmor();

            context.fill(x, y, x + boxW, y + boxH, hexBg());
            context.fill(x, y, x + boxW, y + 2, hexColor2());
            context.fill(x, y + boxH - 1, x + boxW, y + boxH, hexColor1());

            String name = lastTarget.getName().getString();
            if (name.length() > 14) name = name.substring(0, 14) + "..";
            context.drawTextWithShadow(client.textRenderer, Text.literal("§f§l" + name), x + 7, y + 6, 0xFFFFFF);

            String distText = String.format("§7%.1fm", dist);
            int distW = client.textRenderer.getWidth(distText);
            context.drawTextWithShadow(client.textRenderer, Text.literal(distText), x + boxW - distW - 7, y + 6, 0xAAAAAA);

            String hpColor = sakuraTheme ? "§d" : "§9";
            String stats = String.format(hpColor + "❤ %.1f  §f🛡 %d", hp, armor);
            context.drawTextWithShadow(client.textRenderer, Text.literal(stats), x + 7, y + 18, 0xFFFFFF);

            int barW = boxW - 14;
            int filled = (int) (barW * ratio);
            context.fill(x + 7, y + 31, x + 7 + barW, y + 36, 0x44FFFFFF);
            context.fill(x + 7, y + 31, x + 7 + filled, y + 36, hexColor1());
            if (filled > 2) {
                context.fill(x + 7 + filled - 2, y + 31, x + 7 + filled, y + 36, hexColor2());
            }
        }
        }    

    public static class CustomToggle {
        int x, y, w, h;
        String label;
        BooleanSupplier getter;
        Consumer<Boolean> setter;
        public CustomToggle(int x, int y, int w, int h, String label, BooleanSupplier getter, Consumer<Boolean> setter) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.label = label; this.getter = getter; this.setter = setter;
        }

        public boolean isHovered(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    public static class CosmoClickGui extends Screen {
        private int boxX, boxY, boxW, boxH;
        private int themeBtnX, themeBtnY, themeBtnW, themeBtnH;
        private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;
        private final List<CustomToggle> toggles = new ArrayList<>();

        protected CosmoClickGui() {
            super(Text.literal("Cosmo Visuals Menu"));
        }

        @Override
        protected void init() {
            toggles.clear();
            boxW = 330;
            boxH = 216;
            boxX = (this.width - boxW) / 2;
            boxY = (this.height - boxH) / 2;

            themeBtnW = 112; themeBtnH = 18;
            themeBtnX = boxX + boxW - 142; themeBtnY = boxY + 7;

            closeBtnW = 20; closeBtnH = 18;
            closeBtnX = boxX + boxW - 26; closeBtnY = boxY + 7;

            int leftX = boxX + 10;
            int rightX = boxX + 168;
            int startY = boxY + 42;
            int btnW = 152;
            int btnH = 21;

            toggles.add(new CustomToggle(leftX, startY, btnW, btnH, "Top HUD", () -> watermarkEnabled, v -> watermarkEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 24, btnW, btnH, "Target HUD", () -> targetHudEnabled, v -> targetHudEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 48, btnW, btnH, "Target ESP", () -> targetEspEnabled, v -> targetEspEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 72, btnW, btnH, "3D Particles", () -> hitParticlesEnabled, v -> hitParticlesEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 96, btnW, btnH, "3D Trails", () -> trailsEnabled, v -> trailsEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 120, btnW, btnH, "Jump Wave", () -> jumpCirclesEnabled, v -> jumpCirclesEnabled = v));
            toggles.add(new CustomToggle(leftX, startY + 144, btnW, btnH, "Fullbright", () -> fullbrightEnabled, v -> fullbrightEnabled = v));

            toggles.add(new CustomToggle(rightX, startY, btnW, btnH, "Cat Ears (3D)", () -> catEarsEnabled, v -> catEarsEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 24, btnW, btnH, "Cyber Visor (3D)", () -> cyberVisorEnabled, v -> cyberVisorEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 48, btnW, btnH, "Backpack (3D)", () -> backpackEnabled, v -> backpackEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 72, btnW, btnH, "Wings 2.0", () -> cosmoWingsEnabled, v -> cosmoWingsEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 96, btnW, btnH, "Saturn Ring", () -> saturnRingEnabled, v -> saturnRingEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 120, btnW, btnH, "China Hat", () -> chinaHatEnabled, v -> chinaHatEnabled = v));
            toggles.add(new CustomToggle(rightX, startY + 144, btnW, btnH, "Angel Halo", () -> angelHaloEnabled, v -> angelHaloEnabled = v));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                if (mouseX >= closeBtnX && mouseX <= closeBtnX + closeBtnW && mouseY >= closeBtnY && mouseY <= closeBtnY + closeBtnH) {
                    this.close();
                    return true;
                }
                if (mouseX >= themeBtnX && mouseX <= themeBtnX + themeBtnW && mouseY >= themeBtnY && mouseY <= themeBtnY + themeBtnH) {
                    sakuraTheme = !sakuraTheme;
                    return true;
                }
                for (CustomToggle t : toggles) {
                    if (t.isHovered(mouseX, mouseY)) {
                        t.setter.accept(!t.getter.getAsBoolean());
                        return true;
                    }
                }
                if (mouseX < boxX || mouseX > boxX + boxW || mouseY < boxY || mouseY > boxY + boxH) {
                    this.close();
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            this.renderBackground(context, mouseX, mouseY, delta);

            context.fill(boxX, boxY, boxX + boxW, boxY + boxH, hexBg());
            context.fill(boxX, boxY, boxX + boxW / 2, boxY + 2, hexColor1());
            context.fill(boxX + boxW / 2, boxY, boxX + boxW, boxY + 2, hexColor2());
            context.fill(boxX, boxY + boxH - 2, boxX + boxW, boxY + boxH, hexColor1());
            context.fill(boxX, boxY, boxX + 1, boxY + boxH, 0x55FFFFFF);
            context.fill(boxX + boxW - 1, boxY, boxX + boxW, boxY + boxH, 0x55FFFFFF);

            String header = sakuraTheme ? "§d§l🌸 SAKURA VISUALS §f1.3" : "§5§l✦ §9§lCOSMO VISUALS §f1.3";
            context.drawTextWithShadow(this.textRenderer, Text.literal(header), boxX + 12, boxY + 11, 0xFFFFFF);

            context.fill(themeBtnX, themeBtnY, themeBtnX + themeBtnW, themeBtnY + themeBtnH, 0xAA16122E);
            context.fill(themeBtnX, themeBtnY + themeBtnH - 1, themeBtnX + themeBtnW, themeBtnY + themeBtnH, hexColor1());
            String themeText = sakuraTheme ? "§dTheme: SAKURA 🌸" : "§5Theme: §9COSMO ✦";
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(themeText), themeBtnX + themeBtnW / 2, themeBtnY + 5, 0xFFFFFF);

            context.fill(closeBtnX, closeBtnY, closeBtnX + closeBtnW, closeBtnY + closeBtnH, 0xAA3B0D1D);
            context.fill(closeBtnX, closeBtnY + closeBtnH - 1, closeBtnX + closeBtnW, closeBtnY + closeBtnH, 0xFFFF4466);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("§c§l✕"), closeBtnX + closeBtnW / 2, closeBtnY + 5, 0xFFFFFF);

            context.drawTextWithShadow(this.textRenderer, Text.literal("§7Visuals & Combat"), boxX + 12, boxY + 30, 0xAAAAAA);
            context.drawTextWithShadow(this.textRenderer, Text.literal("§73D Skin & Cosmetics"), boxX + 170, boxY + 30, 0xAAAAAA);

            for (CustomToggle t : toggles) {
                boolean active = t.getter.getAsBoolean();
                boolean hover = t.isHovered(mouseX, mouseY);

                int btnBg = active ? (sakuraTheme ? 0xBB3B1328 : 0xBB18143D) : 0x880B091A;
                if (hover) btnBg += 0x22000000;

                context.fill(t.x, t.y, t.x + t.w, t.y + t.h, btnBg);
                context.fill(t.x, t.y, t.x + 3, t.y + t.h, active ? hexColor1() : 0x44FFFFFF);
                if (active) {
                    context.fill(t.x, t.y, t.x + t.w, t.y + 1, 0x44FFFFFF);
                    context.fill(t.x, t.y + t.h - 1, t.x + t.w, t.y + t.h, hexColor2());
                }

                context.drawTextWithShadow(this.textRenderer, Text.literal((active ? "§f" : "§7") + t.label), t.x + 8, t.y + 6, 0xFFFFFF);
                String stateText = active ? (sakuraTheme ? "§dON" : "§bON") : "§8OFF";
                int stateW = this.textRenderer.getWidth(stateText);
                context.drawTextWithShadow(this.textRenderer, Text.literal(stateText), t.x + t.w - stateW - 7, t.y + 6, 0xFFFFFF);
            }

            super.render(context, mouseX, mouseY, delta);
        }
    }
}
