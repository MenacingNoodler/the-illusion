package com.illusionary.client;

import com.illusionary.ModEntities;
import com.illusionary.OpenScreenPayload;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

public class IllusionaryClient implements ClientModInitializer {
    private final Map<KeyMapping, String> keys = new LinkedHashMap<>();

    static void command(String command) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendCommand(command);
    }

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(PuppetRenderer.LAYER, PuppetModel::createLayer);
        EntityRendererRegistry.register(ModEntities.PUPPET, PuppetRenderer::new);

        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("illusionary", "main"));
        bind(category, "menu", GLFW.GLFW_KEY_J, "illusionary");
        bind(category, "eye", GLFW.GLFW_KEY_R, "illusionary use eye");
        bind(category, "rupture", GLFW.GLFW_KEY_G, "illusionary use rupture");
        bind(category, "puppets", GLFW.GLFW_KEY_V, "illusionary use puppets");
        bind(category, "orbit", GLFW.GLFW_KEY_B, "illusionary use orbit");
        bind(category, "dreamscape", GLFW.GLFW_KEY_N, "illusionary use dreamscape");
        bind(category, "reality", GLFW.GLFW_KEY_Y, "illusionary use reality");
        bind(category, "dreamstate", GLFW.GLFW_KEY_U, "illusionary use dreamstate");

        ClientTickEvents.END_CLIENT_TICK.register(client -> keys.forEach((key, command) -> {
            while (key.consumeClick()) command(command);
        }));
        ClientPlayNetworking.registerGlobalReceiver(OpenScreenPayload.TYPE, (payload, context) ->
                context.client().execute(() ->
                        context.client().setScreen(new MenuScreen(payload.page(), payload.status()))));
    }

    private void bind(KeyMapping.Category category, String name, int code, String command) {
        keys.put(KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.illusionary." + name, InputConstants.Type.KEYSYM, code, category)), command);
    }
}
