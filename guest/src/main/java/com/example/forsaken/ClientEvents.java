package com.example.forsaken;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = ForsakenMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ClientEvents {
    private static KeyMapping toggleGuest;
    private static KeyMapping guestHit;
    private static KeyMapping abilityQ;
    private static KeyMapping abilityE;
    private static KeyMapping abilityR;


    public static void registerKeys(RegisterKeyMappingsEvent event) {
        toggleGuest = new KeyMapping("key.forsaken.toggle_guest", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.forsaken");
        guestHit = new KeyMapping("key.forsaken.guest_hit", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.forsaken");
        abilityQ = new KeyMapping("key.forsaken.q", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, "key.categories.forsaken");
        abilityE = new KeyMapping("key.forsaken.e", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E, "key.categories.forsaken");
        abilityR = new KeyMapping("key.forsaken.r", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.forsaken");
        event.register(toggleGuest);
        event.register(guestHit);
        event.register(abilityQ);
        event.register(abilityE);
        event.register(abilityR);
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        while (toggleGuest != null && toggleGuest.consumeClick()) NetworkHandler.sendKey("G");
        while (guestHit != null && guestHit.consumeClick()) NetworkHandler.sendKey("C");
        while (abilityQ != null && abilityQ.consumeClick()) NetworkHandler.sendKey("Q");
        while (abilityE != null && abilityE.consumeClick()) NetworkHandler.sendKey("E");
        while (abilityR != null && abilityR.consumeClick()) NetworkHandler.sendKey("R");
    }

    @SubscribeEvent
    public static void onMouseInput(InputEvent.MouseButton.Pre event) {
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getAction() == GLFW.GLFW_PRESS) {
            if (net.minecraft.client.Minecraft.getInstance().player != null) {
                NetworkHandler.sendKey("LMB");
            }
        }
    }
}

@Mod.EventBusSubscriber(modid = ForsakenMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
class ClientKeyRegistration {
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        ClientEvents.registerKeys(event);
    }
}
