package dev.luvia.lyrics;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.luvia.lyrics.lyrics.LrcParser;
import dev.luvia.lyrics.lyrics.LyricsProvider;
import dev.luvia.lyrics.util.MediaWatcher;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public final class LuviaLyrics implements ClientModInitializer {
    private static final ResourceLocation FONT = ResourceLocation.fromNamespaceAndPath("luvialyrics", "lyrics");

    private LyricsProvider provider;
    private boolean enabled = true;
    private String line = "";
    private long lineSince;

    @Override
    public void onInitializeClient() {
        provider = new LyricsProvider(FabricLoader.getInstance().getConfigDir().resolve("luvia/lyrics").toFile());
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Lyrics aç/kapat", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "Luvia Lyrics"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.consumeClick()) {
                enabled = !enabled;
                if (!enabled) MediaWatcher.stop();
            }
            if (enabled && mc.level != null) update();
        });
        WorldRenderEvents.AFTER_ENTITIES.register(this::render);
    }

    private void update() {
        MediaWatcher.start();
        String next = "";
        if (MediaWatcher.available) {
            boolean spotify = MediaWatcher.app.toLowerCase(java.util.Locale.ROOT).contains("spotify");
            String[] song = LyricsProvider.clean(MediaWatcher.title, MediaWatcher.artist, spotify);
            String key = song[0] + "|" + song[1];
            provider.request(key, song[0], song[1], MediaWatcher.duration);
            LyricsProvider.Result result = provider.result();
            if (result.key().equals(key) && result.state() == LyricsProvider.State.READY) {
                int i = LrcParser.indexAt(result.lines(), MediaWatcher.livePosition());
                if (i >= 0 && i < result.lines().size()) next = result.lines().get(i).text();
            }
        }
        if (!next.equals(line)) {
            line = next;
            lineSince = System.currentTimeMillis();
        }
    }

    private void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || line.isBlank() || mc.options.hideGui || context.consumers() == null) return;

        Camera camera = context.camera();
        double yaw = Math.toRadians(camera.getYRot());
        float anim = Math.min(1f, (System.currentTimeMillis() - lineSince) / 300f);

        Component text = Component.literal(line).withStyle(s -> s.withFont(FONT));
        Font font = mc.font;
        float width = font.width(text);
        float scale = 0.025f * Math.min(1f, 220f / Math.max(1f, width));

        PoseStack pose = context.matrixStack();
        pose.pushPose();
        pose.translate(-Math.sin(yaw) * 4.0, 0.9 - (1f - anim) * 0.25, Math.cos(yaw) * 4.0);
        pose.mulPose(camera.rotation());
        pose.scale(scale, -scale, scale);
        int alpha = Math.max(8, (int) (anim * 255));
        font.drawInBatch(text, -width / 2f, 0f, (alpha << 24) | 0xFFFFFF, true, pose.last().pose(),
                context.consumers(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
        if (context.consumers() instanceof MultiBufferSource.BufferSource buffers) buffers.endBatch();
    }
}
