package com.cosmo.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public class CosmoClient implements ClientModInitializer {

    public static boolean watermarkEnabled = true;
    public static boolean targetHudEnabled = true;
    public static boolean trailsEnabled = true;
    public static boolean hitParticlesEnabled = true;
    public static boolean chinaHatEnabled = true;
    public static boolean saturnRingEnabled = true;
    public static boolean jumpCirclesEnabled = true;
    public static boolean orbitParticlesEnabled = false;
    public static boolean fullbrightEnabled = false;

    private static KeyBinding menuKey;
    private static LivingEntity lastTarget = null;
    private static int targetTimer = 0;
    private static boolean wasOnGround = true;

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cosmo.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.cosmo.visuals"
        ));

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

            if (trailsEnabled && (client.player.getVelocity().x != 0 || client.player.getVelocity().z != 0)) {
                client.world.addParticle(ParticleTypes.END_ROD,
                        client.player.getX(), client.player.getY() + 0.1, client.player.getZ(),
                        0, 0.02, 0);
            }

            boolean onGround = client.player.isOnGround();
            if (jumpCirclesEnabled && wasOnGround && !onGround && client.player.getVelocity().y > 0) {
                for (int i = 0; i < 24; i++) {
                    double angle = (Math.PI * 2 * i) / 24;
                    double vx = Math.cos(angle) * 0.18;
                    double vz = Math.sin(angle) * 0.18;
                    client.world.addParticle(ParticleTypes.WITCH,
                            client.player.getX(), client.player.getY() + 0.05, client.player.getZ(),
                            vx, 0.01, vz);
                }
            }
            wasOnGround = onGround;

            if (orbitParticlesEnabled) {
                double time = (System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2;
                for (int i = 0; i < 2; i++) {
                    double angle = time + i * Math.PI;
                    double ox = client.player.getX() + Math.cos(angle) * 0.75;
                    double oz = client.player.getZ() + Math.sin(angle) * 0.75;
                    client.world.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            ox, client.player.getY() + 1.0, oz, 0, 0, 0);
                }
            }

            if (client.targetedEntity instanceof LivingEntity living && living.isAlive()) {
                lastTarget = living;
                targetTimer = 60;
            } else if (targetTimer > 0) {
                targetTimer--;
                if (targetTimer == 0) lastTarget = null;
            }

            if (hitParticlesEnabled && client.player.handSwinging && client.targetedEntity instanceof LivingEntity target) {
                for (int i = 0; i < 4; i++) {
                    client.world.addParticle(ParticleTypes.HEART,
                            target.getX() + (Math.random() - 0.5),
                            target.getY() + target.getHeight() * 0.7,
                            target.getZ() + (Math.random() - 0.5),
                            0, 0.08, 0);
                }
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(this::onWorldRender);
        HudRenderCallback.EVENT.register(this::onHudRender);
    } private void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.getPerspective().isFirstPerson()) return;
        if (!chinaHatEnabled && !saturnRingEnabled) return;

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) return;

        Vec3d cameraPos = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);

        double px = client.player.prevX + (client.player.getX() - client.player.prevX) * tickDelta - cameraPos.x;
        double py = client.player.prevY + (client.player.getY() - client.player.prevY) * tickDelta - cameraPos.y;
        double pz = client.player.prevZ + (client.player.getZ() - client.player.prevZ) * tickDelta - cameraPos.z;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.gl.ShaderProgramKeys.POSITION_COLOR);
        Tessellator tessellator = Tessellator.getInstance();

        if (chinaHatEnabled) {
            matrices.push();
            double eyeOffset = client.player.getEyeHeight(client.player.getPose()) + 0.28;
            matrices.translate(px, py + eyeOffset, pz);

            BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            buffer.vertex(matrix, 0.0f, 0.34f, 0.0f).color(187, 68, 255, 210);

            int segments = 32;
            float radius = 0.56f;
            for (int i = 0; i <= segments; i++) {
                double angle = (Math.PI * 2 * i) / segments;
                float x = (float) (Math.cos(angle) * radius);
                float z = (float) (Math.sin(angle) * radius);
                int r = (i % 2 == 0) ? 0 : 187;
                int g = (i % 2 == 0) ? 229 : 68;
                buffer.vertex(matrix, x, 0.0f, z).color(r, g, 255, 160);
            }
            BufferRenderer.drawWithGlobalProgram(buffer.end());
            matrices.pop();
        }

        if (saturnRingEnabled) {
            matrices.push();
            matrices.translate(px, py + client.player.getHeight() * 0.55, pz);
            float spin = (System.currentTimeMillis() % 6000L) / 6000.0f * 360.0f;
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(22.0f));

            BufferBuilder ringBuf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f rMatrix = matrices.peek().getPositionMatrix();
            int segments = 48;
            for (int i = 0; i <= segments; i++) {
                double angle = (Math.PI * 2 * i) / segments;
                float cos = (float) Math.cos(angle);
                float sin = (float) Math.sin(angle);
                ringBuf.vertex(rMatrix, cos * 0.72f, 0.0f, sin * 0.72f).color(0, 229, 255, 40);
                ringBuf.vertex(rMatrix, cos * 0.96f, 0.0f, sin * 0.96f).color(187, 68, 255, 190);
            }
            BufferRenderer.drawWithGlobalProgram(ringBuf.end());
            matrices.pop();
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
            String text = "§d§lCOSMO §7| §b" + fps + " FPS §7| §f" + bx + " " + by + " " + bz;
            int width = client.textRenderer.getWidth(text) + 16;
            int x = (screenW - width) / 2;
            int y = 6;

            context.fill(x, y, x + width, y + 17, 0xBB100820);
            context.fill(x, y, x + width / 2, y + 2, 0xFFBB44FF);
            context.fill(x + width / 2, y, x + width, y + 2, 0xFF00E5FF);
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

            context.fill(x, y, x + boxW, y + boxH, 0xCC100820);
            context.fill(x, y, x + boxW, y + 2, 0xFF00E5FF);
            context.fill(x, y + boxH - 1, x + boxW, y + boxH, 0x66BB44FF);

            String name = lastTarget.getName().getString();
            if (name.length() > 14) name = name.substring(0, 14) + "..";
            context.drawTextWithShadow(client.textRenderer, Text.literal("§f§l" + name), x + 7, y + 6, 0xFFFFFF);

            String distText = String.format("§7%.1fm", dist);
            int distW = client.textRenderer.getWidth(distText);
            context.drawTextWithShadow(client.textRenderer, Text.literal(distText), x + boxW - distW - 7, y + 6, 0xAAAAAA);

            String stats = String.format("§d❤ %.1f  §b🛡 %d", hp, armor);
            context.drawTextWithShadow(client.textRenderer, Text.literal(stats), x + 7, y + 18, 0xFFFFFF);

            int barW = boxW - 14;
            int filled = (int) (barW * ratio);
            context.fill(x + 7, y + 31, x + 7 + barW, y + 36, 0x44FFFFFF);
            context.fill(x + 7, y + 31, x + 7 + filled, y + 36, 0xFFBB44FF);
            if (filled > 2) {
                context.fill(x + 7 + filled - 2, y + 31, x + 7 + filled, y + 36, 0xFF00E5FF);
            }
        }
    }

    public static class CosmoClickGui extends Screen {
        protected CosmoClickGui() {
            super(Text.literal("Cosmo Visuals Menu"));
        }

        @Override
        protected void init() {
            int leftX = this.width / 2 - 155;
            int rightX = this.width / 2 + 5;
            int startY = this.height / 2 - 65;

            this.addDrawableChild(ButtonWidget.builder(getLabel("Top HUD", watermarkEnabled), b -> {
                watermarkEnabled = !watermarkEnabled;
                b.setMessage(getLabel("Top HUD", watermarkEnabled));
            }).dimensions(leftX, startY, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Target HUD", targetHudEnabled), b -> {
                targetHudEnabled = !targetHudEnabled;
                b.setMessage(getLabel("Target HUD", targetHudEnabled));
            }).dimensions(leftX, startY + 25, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Hit Hearts", hitParticlesEnabled), b -> {
                hitParticlesEnabled = !hitParticlesEnabled;
                b.setMessage(getLabel("Hit Hearts", hitParticlesEnabled));
            }).dimensions(leftX, startY + 50, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Fullbright", fullbrightEnabled), b -> {
                fullbrightEnabled = !fullbrightEnabled;
                b.setMessage(getLabel("Fullbright", fullbrightEnabled));
            }).dimensions(leftX, startY + 75, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("China Hat", chinaHatEnabled), b -> {
                chinaHatEnabled = !chinaHatEnabled;
                b.setMessage(getLabel("China Hat", chinaHatEnabled));
            }).dimensions(rightX, startY, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Saturn Ring", saturnRingEnabled), b -> {
                saturnRingEnabled = !saturnRingEnabled;
                b.setMessage(getLabel("Saturn Ring", saturnRingEnabled));
            }).dimensions(rightX, startY + 25, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Neon Trails", trailsEnabled), b -> {
                trailsEnabled = !trailsEnabled;
                b.setMessage(getLabel("Neon Trails", trailsEnabled));
            }).dimensions(rightX, startY + 50, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Jump Circles", jumpCirclesEnabled), b -> {
                jumpCirclesEnabled = !jumpCirclesEnabled;
                b.setMessage(getLabel("Jump Circles", jumpCirclesEnabled));
            }).dimensions(rightX, startY + 75, 150, 20).build());

            this.addDrawableChild(ButtonWidget.builder(getLabel("Cosmo Orbit", orbitParticlesEnabled), b -> {
                orbitParticlesEnabled = !orbitParticlesEnabled;
                b.setMessage(getLabel("Cosmo Orbit", orbitParticlesEnabled));
            }).dimensions(this.width / 2 - 75, startY + 102, 150, 20).build());
        }

        private Text getLabel(String name, boolean state) {
            return Text.literal(name + ": " + (state ? "§aON" : "§cOFF"));
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            this.renderBackground(context, mouseX, mouseY, delta);
            int centerX = this.width / 2;
            int startY = this.height / 2 - 88;
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("§d§l✦ COSMO VISUALS v1.1 ✦"), centerX, startY, 0xFFFFFF);
            super.render(context, mouseX, mouseY, delta);
        }
    }
}
