package com.cosmo.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class CosmoClient implements ClientModInitializer {

    public enum Theme {
        COSMO("COSMO ✦", 0xFF7B5CFF, 0xFF3A8DFF, 0xFF1A162E),
        SAKURA("SAKURA 🌸", 0xFFFF7EB6, 0xFFFFB3D9, 0xFF2B1622);

        public final String label;
        public final int primary;
        public final int secondary;
        public final int panelBg;

        Theme(String label, int primary, int secondary, int panelBg) {
            this.label = label;
            this.primary = primary;
            this.secondary = secondary;
            this.panelBg = panelBg;
        }
    }

    public static class ModConfig {
        public Theme theme = Theme.COSMO;
        public boolean topHud = true;
        public boolean targetHud = true;
        public boolean targetEsp = true;
        public boolean particles3d = true;
        public boolean trails3d = true;
        public boolean jumpWave = true;
        public boolean fullbright = false;
        public boolean handGlow = true;

        public boolean catEars = false;
        public boolean cyberVisor = false;
        public boolean backpack = false;
        public boolean wings2 = false;
        public boolean saturnRing = false;
        public boolean chinaHat = false;
        public boolean angelHalo = false;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path configPath;

    public static ModConfig config = new ModConfig();
    private static KeyBinding openMenuKey;

    private static LivingEntity lastTarget = null;
    private static long lastTargetTime = 0L;
    private static long lastHitFlashTime = 0L;
    private static boolean wasOnGround = true;
    private static Vec3d lastTrailPos = null;

    private static final List<Particle3D> particles = new ArrayList<>();
    private static final List<JumpRing3D> jumpRings = new ArrayList<>();

    private record Particle3D(Vec3d pos, Vec3d vel, long bornMs, long lifeMs, boolean petal) {}
    private record JumpRing3D(Vec3d center, long bornMs, long lifeMs) {}

    @Override
    public void onInitializeClient() {
        MinecraftClient mc = MinecraftClient.getInstance();
        configPath = mc.runDirectory.toPath().resolve("config").resolve("cosmo_visuals_config.json");
        loadConfig();

        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cosmo.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.cosmo.visuals"
        ));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient && player.getUuid().equals(mc.player != null ? mc.player.getUuid() : null)) {
                lastHitFlashTime = System.currentTimeMillis();
                if (entity instanceof LivingEntity living) {
                    lastTarget = living;
                    lastTargetTime = System.currentTimeMillis();
                    if (config.particles3d) {
                        spawnHitBurst(living.getPos().add(0, living.getHeight() * 0.55, 0));
                    }
                }
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) return;

            while (openMenuKey.wasPressed()) {
                if (client.currentScreen instanceof ClickGuiScreen) {
                    client.setScreen(null);
                } else {
                    client.setScreen(new ClickGuiScreen());
                }
            }

            long now = System.currentTimeMillis();
            Vec3d pos = client.player.getPos();

            if (config.jumpWave && wasOnGround && !client.player.isOnGround() && client.player.getVelocity().y > 0.1) {
                jumpRings.add(new JumpRing3D(pos.add(0, 0.06, 0), now, 650L));
            }
            wasOnGround = client.player.isOnGround();

            if (config.trails3d && client.player.getVelocity().horizontalLengthSquared() > 0.002) {
                if (lastTrailPos == null || lastTrailPos.squaredDistanceTo(pos) > 0.09) {
                    lastTrailPos = pos;
                    boolean petal = config.theme == Theme.SAKURA;
                    particles.add(new Particle3D(
                            pos.add(0, 0.25, 0),
                            new Vec3d((Math.random() - 0.5) * 0.015, 0.015 + Math.random() * 0.015, (Math.random() - 0.5) * 0.015),
                            now,
                            750L,
                            petal
                    ));
                }
            }

            Iterator<Particle3D> pIt = particles.iterator();
            while (pIt.hasNext()) {
                if (now - pIt.next().bornMs() > 900L) pIt.remove();
            }

            Iterator<JumpRing3D> rIt = jumpRings.iterator();
            while (rIt.hasNext()) {
                JumpRing3D r = rIt.next();
                if (now - r.bornMs() > r.lifeMs()) rIt.remove();
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.options.hudHidden) return;
            if (client.currentScreen instanceof ClickGuiScreen) return;

            if (config.topHud) {
                renderTopHud(drawContext, client);
            }
            if (config.targetHud) {
                renderTargetHud(drawContext, client);
            }
            if (config.handGlow) {
                renderHandAccentBar(drawContext, client);
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.world == null || client.player == null) return;

            MatrixStack matrices = context.matrixStack();
            Vec3d cam = context.camera().getPos();
            long now = System.currentTimeMillis();

            // Активируем шейдер для 3D-рисования
            RenderSystem.setShader(net.minecraft.client.render.GameRenderer::getPositionColorProgram); 
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();

            if (config.targetEsp && lastTarget != null && lastTarget.isAlive() && now - lastTargetTime < 2500L) {
                if (client.player.squaredDistanceTo(lastTarget) < 64.0) {
                    renderTargetRing(matrices, cam, lastTarget, now);
                }
            }

            if (config.jumpWave) {
                for (JumpRing3D ring : jumpRings) {
                    renderJumpRing(matrices, cam, ring, now);
                }
            }

            if (config.particles3d) {
                for (Particle3D p : particles) {
                    render3DParticle(matrices, cam, p, now);
                }
            }

            for (PlayerEntity player : client.world.getPlayers()) {
                if (player == client.player && client.options.getPerspective().isFirstPerson()) {
                    continue;
                }
                renderPlayerCosmetics(matrices, cam, player, now);
            }

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        });
    }

    private static void spawnHitBurst(Vec3d center) {
        long now = System.currentTimeMillis();
        boolean petal = config.theme == Theme.SAKURA;
        for (int i = 0; i < 10; i++) {
            double angle = (Math.PI * 2.0 * i) / 10.0;
            Vec3d vel = new Vec3d(Math.cos(angle) * 0.05, 0.03 + Math.random() * 0.04, Math.sin(angle) * 0.05);
            particles.add(new Particle3D(center, vel, now, 550L, petal));
        }
    }

    private static void renderTopHud(DrawContext ctx, MinecraftClient client) {
        int w = ctx.getScaledWindowWidth();
        int fps = client.getCurrentFps();
        int x = MathHelper.floor(client.player.getX());
        int y = MathHelper.floor(client.player.getY());
        int z = MathHelper.floor(client.player.getZ());

        String text = config.theme.label + " | " + fps + " FPS | " + x + " " + y + " " + z;
        TextRenderer tr = client.textRenderer;
        int tw = tr.getWidth(text);
        int boxW = tw + 16;
        int boxH = 16;
        int bx = (w - boxW) / 2;
        int by = 6;

        ctx.fill(bx, by, bx + boxW, by + boxH, 0xCC12121A);
        ctx.fill(bx, by, bx + boxW, by + 2, config.theme.primary);
        ctx.drawTextWithShadow(tr, text, bx + 8, by + 4, 0xFFFFFFFF);
    }

    private static void renderTargetHud(DrawContext ctx, MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (lastTarget == null || !lastTarget.isAlive() || now - lastTargetTime > 2500L) return;
        if (client.player.squaredDistanceTo(lastTarget) > 64.0) return;

        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        int bx = w / 2 + 18;
        int by = h / 2 - 18;
        int bw = 116;
        int bh = 34;

        float hpRatio = MathHelper.clamp(lastTarget.getHealth() / Math.max(1.0f, lastTarget.getMaxHealth()), 0.0f, 1.0f);
        int armor = lastTarget.getArmor();
        float dist = client.player.distanceTo(lastTarget);

        ctx.fill(bx, by, bx + bw, by + bh, 0xCC12121A);
        ctx.fill(bx, by, bx + bw, by + 1, config.theme.secondary);

        TextRenderer tr = client.textRenderer;
        String name = lastTarget.getName().getString();
        if (name.length() > 14) name = name.substring(0, 14) + "…";
        ctx.drawTextWithShadow(tr, name, bx + 6, by + 4, 0xFFFFFFFF);

        String meta = String.format("🛡%d  %.1fm", armor, dist);
        ctx.drawTextWithShadow(tr, meta, bx + 6, by + 14, 0xFFCFD6E6);

        int barX = bx + 6;
        int barY = by + 25;
        int barW = bw - 12;
        ctx.fill(barX, barY, barX + barW, barY + 5, 0xFF282A36);
        ctx.fill(barX, barY, barX + (int) (barW * hpRatio), barY + 5, config.theme.primary);
    }

    private static void renderHandAccentBar(DrawContext ctx, MinecraftClient client) {
        ItemStack main = client.player.getMainHandStack();
        ItemStack off = client.player.getOffHandStack();
        if (main.isEmpty() && off.isEmpty()) return;

        long dt = System.currentTimeMillis() - lastHitFlashTime;
        float pulse = dt < 220L ? 1.0f - (dt / 220.0f) : 0.0f;

        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        int baseColor = config.theme.primary;
        int alpha = MathHelper.clamp((int) (110 + pulse * 130), 0, 255);
        int color = (alpha << 24) | (baseColor & 0x00FFFFFF);

        ctx.fill(w / 2 - 22, h - 27, w / 2 + 22, h - 25, color);
    }

    private static void renderTargetRing(MatrixStack matrices, Vec3d cam, LivingEntity target, long now) {
        matrices.push();
        double x = target.getX() - cam.x;
        double y = target.getY() - cam.y + 0.15;
        double z = target.getZ() - cam.z;
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 3600L) / 10.0f));

        drawRing(matrices, 0.65f, 0.72f, config.theme.primary, 0xAA);
        matrices.pop();
    }

    private static void renderJumpRing(MatrixStack matrices, Vec3d cam, JumpRing3D ring, long now) {
        float t = MathHelper.clamp((now - ring.bornMs()) / (float) ring.lifeMs(), 0.0f, 1.0f);
        float radius = 0.25f + t * 1.15f;
        int alpha = (int) ((1.0f - t) * 180.0f);

        matrices.push();
        matrices.translate(ring.center().x - cam.x, ring.center().y - cam.y, ring.center().z - cam.z);
        drawRing(matrices, radius, radius + 0.08f, config.theme.secondary, alpha);
        matrices.pop();
    }

    private static void drawRing(MatrixStack matrices, float innerR, float outerR, int rgb, int alpha) {
        Matrix4f mat = matrices.peek().getPositionMatrix();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);

        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float a = MathHelper.clamp(alpha / 255.0f, 0.0f, 1.0f);

        int segs = 32;
        for (int i = 0; i <= segs; i++) {
            double ang = (Math.PI * 2.0 * i) / segs;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            buf.vertex(mat, cos * innerR, 0.0f, sin * innerR).color(r, g, b, a);
            buf.vertex(mat, cos * outerR, 0.0f, sin * outerR).color(r, g, b, a);
        }
        BuiltBuffer built = buf.end();
        BufferRenderer.drawWithGlobalProgram(built);
    }

    private static void render3DParticle(MatrixStack matrices, Vec3d cam, Particle3D p, long now) {
        float age = (now - p.bornMs()) / (float) p.lifeMs();
        if (age > 1.0f) return;

        Vec3d cur = p.pos().add(p.vel().multiply((now - p.bornMs()) / 16.0));
        float size = p.petal() ? 0.09f * (1.0f - age * 0.5f) : 0.07f * (1.0f - age * 0.5f);
        int alpha = (int) ((1.0f - age) * 210.0f);
        int rgb = p.petal() ? 0xFFFF9EC7 : config.theme.primary;

        matrices.push();
        matrices.translate(cur.x - cam.x, cur.y - cam.y, cur.z - cam.z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 2000L) * 0.18f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(35.0f));
        drawBox(matrices, -size, -size * 0.35f, -size, size, size * 0.35f, size, rgb, alpha);
        matrices.pop();
    }

    private static void renderPlayerCosmetics(MatrixStack matrices, Vec3d cam, PlayerEntity player, long now) {
        matrices.push();
        matrices.translate(player.getX() - cam.x, player.getY() - cam.y, player.getZ() - cam.z);

        float bodyYaw = player.bodyYaw;
        float headYaw = player.headYaw;
        float pitch = player.getPitch();
        float swing = MathHelper.sin(player.limbAnimator.getPos() * 0.6662f) * player.limbAnimator.getSpeed();

        matrices.push();
        matrices.translate(0.0, player.getHeight() - 0.25, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-headYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));

        if (config.catEars) {
            renderDetailedCatEars(matrices, swing);
        }
        if (config.cyberVisor) {
            renderDetailedGlasses(matrices);
        }
        if (config.chinaHat) {
            drawBox(matrices, -0.45f, 0.28f, -0.45f, 0.45f, 0.33f, 0.45f, 0xFF3A3E4A, 255);
            drawBox(matrices, -0.22f, 0.33f, -0.22f, 0.22f, 0.44f, 0.22f, 0xFF2B2E38, 255);
        }
        if (config.angelHalo) {
            matrices.push();
            matrices.translate(0.0, 0.46, 0.0);
            drawRing(matrices, 0.22f, 0.28f, 0xFFF2D479, 235);
            matrices.pop();
        }
        matrices.pop();

        matrices.push();
        matrices.translate(0.0, player.getHeight() - 0.55, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

        if (config.backpack) {
            renderDetailedBackpack(matrices, swing);
        }
        if (config.wings2) {
            float flap = (float) Math.sin(now * 0.008) * 0.18f;
            matrices.push();
            matrices.translate(0.0, 0.12, 0.16);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(25.0f + flap * 45.0f));
            drawBox(matrices, 0.02f, -0.24f, 0.0f, 0.46f, 0.24f, 0.04f, 0xFF232631, 255);
            drawBox(matrices, 0.08f, -0.16f, 0.03f, 0.38f, 0.16f, 0.05f, config.theme.primary, 210);
            matrices.pop();

            matrices.push();
            matrices.translate(0.0, 0.12, 0.16);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-25.0f - flap * 45.0f));
            drawBox(matrices, -0.46f, -0.24f, 0.0f, -0.02f, 0.24f, 0.04f, 0xFF232631, 255);
            drawBox(matrices, -0.38f, -0.16f, 0.03f, -0.08f, 0.16f, 0.05f, config.theme.primary, 210);
            matrices.pop();
        }
        if (config.saturnRing) {
            matrices.push();
            matrices.translate(0.0, 0.05, 0.0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(22.0f));
            drawRing(matrices, 0.55f, 0.66f, 0xFFD6BE8A, 210);
            matrices.pop();
        }
        matrices.pop();

        matrices.pop();
    }

    private static void renderDetailedCatEars(MatrixStack matrices, float swing) {
        int outerFur = config.theme == Theme.SAKURA ? 0xFFF2C6D8 : 0xFF2D313D;
        int tipFur = config.theme == Theme.SAKURA ? 0xFFE3A6C0 : 0xFF20232C;
        int innerEar = config.theme == Theme.SAKURA ? 0xFFD97C9F : 0xFF6B5B95;

        matrices.push();
        matrices.translate(-0.22, 0.25, -0.02);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(10.0f + swing * 6.0f));
        drawBox(matrices, -0.11f, 0.0f, -0.07f, 0.11f, 0.11f, 0.07f, outerFur, 255);
        drawBox(matrices, -0.07f, 0.11f, -0.05f, 0.07f, 0.20f, 0.05f, tipFur, 255);
        drawBox(matrices, -0.05f, 0.02f, -0.08f, 0.05f, 0.13f, -0.05f, innerEar, 255);
        matrices.pop();

        matrices.push();
        matrices.translate(0.22, 0.25, -0.02);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-10.0f - swing * 6.0f));
        drawBox(matrices, -0.11f, 0.0f, -0.07f, 0.11f, 0.11f, 0.07f, outerFur, 255);
        drawBox(matrices, -0.07f, 0.11f, -0.05f, 0.07f, 0.20f, 0.05f, tipFur, 255);
        drawBox(matrices, -0.05f, 0.02f, -0.08f, 0.05f, 0.13f, -0.05f, innerEar, 255);
        matrices.pop();
    }

    private static void renderDetailedGlasses(MatrixStack matrices) {
        int frameColor = 0xFF1C1F26;
        int lensColor = config.theme == Theme.SAKURA ? 0xFF8C5A72 : 0xFF3E5278;

        drawBox(matrices, -0.26f, 0.01f, -0.27f, -0.04f, 0.13f, -0.23f, frameColor, 255);
        drawBox(matrices, 0.04f, 0.01f, -0.27f, 0.26f, 0.13f, -0.23f, frameColor, 255);
        drawBox(matrices, -0.04f, 0.06f, -0.26f, 0.04f, 0.10f, -0.24f, frameColor, 255);

        drawBox(matrices, -0.23f, 0.03f, -0.265f, -0.07f, 0.11f, -0.245f, lensColor, 235);
        drawBox(matrices, 0.07f, 0.03f, -0.265f, 0.23f, 0.11f, -0.245f, lensColor, 235);

        drawBox(matrices, -0.27f, 0.07f, -0.24f, -0.25f, 0.11f, 0.22f, frameColor, 255);
        drawBox(matrices, 0.25f, 0.07f, -0.24f, 0.27f, 0.11f, 0.22f, frameColor, 255);
    }

    private static void renderDetailedBackpack(MatrixStack matrices, float swing) {
        int mainBody = 0xFF4A3B32;
        int flapColor = 0xFF382C25;
        int pocketColor = 0xFF5C4A3F;
        int strapColor = 0xFF28221E;

        matrices.push();
        matrices.translate(0.0, 0.0, swing * 0.02);

        drawBox(matrices, -0.22f, -0.22f, 0.13f, 0.22f, 0.22f, 0.27f, mainBody, 255);
        drawBox(matrices, -0.23f, 0.08f, 0.12f, 0.23f, 0.23f, 0.28f, flapColor, 255);
        drawBox(matrices, -0.15f, -0.18f, 0.26f, 0.15f, 0.02f, 0.31f, pocketColor, 255);
        drawBox(matrices, -0.04f, 0.04f, 0.275f, 0.04f, 0.11f, 0.295f, 0xFFC4A265, 255);

        drawBox(matrices, -0.21f, -0.20f, -0.13f, -0.13f, 0.21f, 0.14f, strapColor, 255);
        drawBox(matrices, 0.13f, -0.20f, -0.13f, 0.21f, 0.21f, 0.14f, strapColor, 255);

        matrices.pop();
    }

    private static void drawBox(MatrixStack matrices, float x1, float y1, float z1, float x2, float y2, float z2, int rgb, int alpha) {
        Matrix4f mat = matrices.peek().getPositionMatrix();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float a = MathHelper.clamp(alpha / 255.0f, 0.0f, 1.0f);

        buf.vertex(mat, x1, y1, z2).color(r, g, b, a);
        buf.vertex(mat, x2, y1, z2).color(r, g, b, a);
        buf.vertex(mat, x2, y2, z2).color(r, g, b, a);
        buf.vertex(mat, x1, y2, z2).color(r, g, b, a);

        buf.vertex(mat, x2, y1, z1).color(r * 0.8f, g * 0.8f, b * 0.8f, a);
        buf.vertex(mat, x1, y1, z1).color(r * 0.8f, g * 0.8f, b * 0.8f, a);
        buf.vertex(mat, x1, y2, z1).color(r * 0.8f, g * 0.8f, b * 0.8f, a);
        buf.vertex(mat, x2, y2, z1).color(r * 0.8f, g * 0.8f, b * 0.8f, a);

        buf.vertex(mat, x1, y1, z1).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x1, y1, z2).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x1, y2, z2).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x1, y2, z1).color(r * 0.9f, g * 0.9f, b * 0.9f, a);

        buf.vertex(mat, x2, y1, z2).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x2, y1, z1).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x2, y2, z1).color(r * 0.9f, g * 0.9f, b * 0.9f, a);
        buf.vertex(mat, x2, y2, z2).color(r * 0.9f, g * 0.9f, b * 0.9f, a);

        buf.vertex(mat, x1, y2, z2).color(r, g, b, a);
        buf.vertex(mat, x2, y2, z2).color(r, g, b, a);
        buf.vertex(mat, x2, y2, z1).color(r, g, b, a);
        buf.vertex(mat, x1, y2, z1).color(r, g, b, a);

        buf.vertex(mat, x1, y1, z1).color(r * 0.7f, g * 0.7f, b * 0.7f, a);
        buf.vertex(mat, x2, y1, z1).color(r * 0.7f, g * 0.7f, b * 0.7f, a);
        buf.vertex(mat, x2, y1, z2).color(r * 0.7f, g * 0.7f, b * 0.7f, a);
        buf.vertex(mat, x1, y1, z2).color(r * 0.7f, g * 0.7f, b * 0.7f, a);

        BuiltBuffer built = buf.end();
        BufferRenderer.drawWithGlobalProgram(built);
    }

    public static void saveConfig() {
        if (configPath == null) return;
        try {
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, GSON.toJson(config), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static void loadConfig() {
        if (configPath == null || !Files.exists(configPath)) return;
        try {
            String raw = Files.readString(configPath, StandardCharsets.UTF_8);
            ModConfig loaded = GSON.fromJson(raw, ModConfig.class);
            if (loaded != null) {
                config = loaded;
                if (config.theme == null) config.theme = Theme.COSMO;
            }
        } catch (Exception ignored) {
        }
    }

    private static void applyPreset(String preset) {
        if ("COSMO".equals(preset)) {
            config.theme = Theme.COSMO;
            config.topHud = true;
            config.targetHud = true;
            config.targetEsp = true;
            config.particles3d = true;
            config.trails3d = true;
            config.jumpWave = true;
            config.handGlow = true;
            config.cyberVisor = true;
            config.backpack = true;
            config.catEars = false;
        } else if ("SAKURA".equals(preset)) {
            config.theme = Theme.SAKURA;
            config.topHud = true;
            config.targetHud = true;
            config.targetEsp = true;
            config.particles3d = true;
            config.trails3d = true;
            config.jumpWave = true;
            config.handGlow = true;
            config.catEars = true;
            config.backpack = true;
            config.cyberVisor = false;
        } else {
            config.topHud = true;
            config.targetHud = false;
            config.targetEsp = false;
            config.particles3d = false;
            config.trails3d = false;
            config.jumpWave = false;
            config.handGlow = false;
            config.catEars = false;
            config.cyberVisor = false;
            config.backpack = false;
            config.wings2 = false;
            config.saturnRing = false;
            config.chinaHat = false;
            config.angelHalo = false;
        }
        saveConfig();
    }

    public static class ClickGuiScreen extends Screen {

        private record ToggleRow(String label, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter) {}

        private final List<ToggleRow> leftRows = new ArrayList<>();
        private final List<ToggleRow> rightRows = new ArrayList<>();

        private int winX, winY, winW, winH;

        public ClickGuiScreen() {
            super(Text.literal("Cosmo Visuals"));
            leftRows.add(new ToggleRow("Top HUD", () -> config.topHud, v -> config.topHud = v));
            leftRows.add(new ToggleRow("Target HUD", () -> config.targetHud, v -> config.targetHud = v));
            leftRows.add(new ToggleRow("Target ESP", () -> config.targetEsp, v -> config.targetEsp = v));
            leftRows.add(new ToggleRow("3D Particles", () -> config.particles3d, v -> config.particles3d = v));
            leftRows.add(new ToggleRow("3D Trails", () -> config.trails3d, v -> config.trails3d = v));
            leftRows.add(new ToggleRow("Jump Wave", () -> config.jumpWave, v -> config.jumpWave = v));
            leftRows.add(new ToggleRow("Hand Glow", () -> config.handGlow, v -> config.handGlow = v));

            rightRows.add(new ToggleRow("Cat Ears", () -> config.catEars, v -> config.catEars = v));
            rightRows.add(new ToggleRow("Glasses", () -> config.cyberVisor, v -> config.cyberVisor = v));
            rightRows.add(new ToggleRow("Backpack", () -> config.backpack, v -> config.backpack = v));
            rightRows.add(new ToggleRow("Wings 2.0", () -> config.wings2, v -> config.wings2 = v));
            rightRows.add(new ToggleRow("Saturn Ring", () -> config.saturnRing, v -> config.saturnRing = v));
            rightRows.add(new ToggleRow("China Hat", () -> config.chinaHat, v -> config.chinaHat = v));
            rightRows.add(new ToggleRow("Angel Halo", () -> config.angelHalo, v -> config.angelHalo = v));
        }

        @Override
        public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
            // Без ванильного blur-эффекта
        }

        @Override
        public boolean shouldPause() {
            return false;
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            // В 1.21.4 сначала нужно отрисовать фон, чтобы не было артефактов
            this.renderBackground(ctx, mouseX, mouseY, delta);

            winW = Math.min(this.width - 24, 340);
            winH = Math.min(this.height - 24, 214);
            winX = (this.width - winW) / 2;
            winY = (this.height - winH) / 2;

            ctx.fill(0, 0, this.width, this.height, 0x66000000);
            ctx.fill(winX, winY, winX + winW, winY + winH, config.theme.panelBg);
            ctx.fill(winX, winY, winX + winW, winY + 2, config.theme.primary);

            int headerH = 22;
            ctx.fill(winX, winY + 2, winX + winW, winY + headerH, 0xCC0D0E14);
            ctx.drawTextWithShadow(textRenderer, "COSMO VISUALS", winX + 10, winY + 8, 0xFFFFFFFF);

            int themeBtnW = 76;
            int themeBtnX = winX + winW - themeBtnW - 26;
            ctx.fill(themeBtnX, winY + 5, themeBtnX + themeBtnW, winY + 19, config.theme.primary);
            ctx.drawCenteredTextWithShadow(textRenderer, config.theme.label, themeBtnX + themeBtnW / 2, winY + 8, 0xFFFFFFFF);

            int closeX = winX + winW - 20;
            ctx.fill(closeX, winY + 5, closeX + 15, winY + 19, 0xAA8E2430);
            ctx.drawCenteredTextWithShadow(textRenderer, "✕", closeX + 7, winY + 8, 0xFFFFFFFF);

            int colW = (winW - 24) / 2;
            int leftX = winX + 8;
            int rightX = winX + 16 + colW;
            int startY = winY + headerH + 6;
            int rowH = 18;

            ctx.drawTextWithShadow(textRenderer, "Visuals & 1st Person", leftX, startY, 0xFFB8C0D8);
            ctx.drawTextWithShadow(textRenderer, "3D Cosmetics", rightX, startY, 0xFFB8C0D8);

            int listTop = startY + 12;
            drawColumn(ctx, leftRows, leftX, listTop, colW, rowH);
            drawColumn(ctx, rightRows, rightX, listTop, colW, rowH);

            int presetY = winY + winH - 22;
            int pW = (winW - 32) / 3;
            drawPresetButton(ctx, leftX, presetY, pW, "COSMO");
            drawPresetButton(ctx, leftX + pW + 8, presetY, pW, "SAKURA");
            drawPresetButton(ctx, leftX + (pW + 8) * 2, presetY, pW, "CLEAN");
        }

        private void drawColumn(DrawContext ctx, List<ToggleRow> rows, int x, int y, int w, int rowH) {
            for (int i = 0; i < rows.size(); i++) {
                ToggleRow row = rows.get(i);
                int ry = y + i * rowH;
                boolean on = row.getter().getAsBoolean();
                ctx.fill(x, ry, x + w, ry + rowH - 2, on ? 0x663A3E5C : 0x55181A26);
                ctx.drawTextWithShadow(textRenderer, row.label(), x + 6, ry + 4, 0xFFFFFFFF);
                ctx.drawTextWithShadow(textRenderer, on ? "ON" : "OFF", x + w - 24, ry + 4, on ? config.theme.primary : 0xFF8890A6);
            }
        }

        private void drawPresetButton(DrawContext ctx, int x, int y, int w, String label) {
            ctx.fill(x, y, x + w, y + 15, 0x8824283A);
            ctx.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 4, 0xFFFFFFFF);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

            int mx = (int) mouseX;
            int my = (int) mouseY;

            if (mx < winX || mx > winX + winW || my < winY || my > winY + winH) {
                this.close();
                return true;
            }

            int themeBtnW = 76;
            int themeBtnX = winX + winW - themeBtnW - 26;
            if (mx >= themeBtnX && mx <= themeBtnX + themeBtnW && my >= winY + 5 && my <= winY + 19) {
                config.theme = (config.theme == Theme.COSMO) ? Theme.SAKURA : Theme.COSMO;
                saveConfig();
                return true;
            }

            int closeX = winX + winW - 20;
            if (mx >= closeX && mx <= closeX + 15 && my >= winY + 5 && my <= winY + 19) {
                this.close();
                return true;
            }

            int headerH = 22;
            int colW = (winW - 24) / 2;
            int leftX = winX + 8;
            int rightX = winX + 16 + colW;
            int listTop = winY + headerH + 18;
            int rowH = 18;

            if (handleColumnClick(leftRows, leftX, listTop, colW, rowH, mx, my)
                    || handleColumnClick(rightRows, rightX, listTop, colW, rowH, mx, my)) {
                saveConfig();
                return true;
            }

            int presetY = winY + winH - 22;
            int pW = (winW - 32) / 3;
            if (my >= presetY && my <= presetY + 15) {
                if (mx >= leftX && mx <= leftX + pW) {
                    applyPreset("COSMO");
                    return true;
                }
                if (mx >= leftX + pW + 8 && mx <= leftX + pW + 8 + pW) {
                    applyPreset("SAKURA");
                    return true;
                }
                if (mx >= leftX + (pW + 8) * 2 && mx <= leftX + (pW + 8) * 2 + pW) {
                    applyPreset("CLEAN");
                    return true;
                }
            }

            return super.mouseClicked(mouseX, mouseY, button);
        }

        private boolean handleColumnClick(List<ToggleRow> rows, int x, int y, int w, int rowH, int mx, int my) {
            if (mx < x || mx > x + w) return false;
            for (int i = 0; i < rows.size(); i++) {
                int ry = y + i * rowH;
                if (my >= ry && my <= ry + rowH - 2) {
                    ToggleRow row = rows.get(i);
                    row.setter().accept(!row.getter().getAsBoolean());
                    return true;
                }
            }
            return false;
        }
    }
    }
