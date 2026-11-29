package com.jjkmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class JJKClient implements ClientModInitializer {
	private static final KeyMapping[] USE_ABILITIES = {
			registerAbilityKey("key.jjk.ability_1", 82),
			registerAbilityKey("key.jjk.ability_2", 70),
			registerAbilityKey("key.jjk.ability_3", 71)
	};

	private static KeyMapping registerAbilityKey(String translationKey, int keyCode) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(translationKey, InputConstants.Type.KEYBOARD, keyCode, KeyMapping.Category.MISC));
	}

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(JJK.TECHNIQUE_STATE_TYPE, (payload, context) ->
				context.client().execute(() -> AbilityHotbarHud.setTechnique(payload.techniqueId())));
		ClientPlayNetworking.registerGlobalReceiver(JJK.COOLDOWN_TYPE, (payload, context) ->
				context.client().execute(() -> AbilityHotbarHud.setCooldown(payload.slot(), payload.remainingTicks())));
		ClientPlayNetworking.registerGlobalReceiver(JJK.CURSED_ENERGY_TYPE, (payload, context) ->
				context.client().execute(() -> AbilityHotbarHud.setCursedEnergy(payload.current(), payload.maximum())));
		ClientPlayNetworking.registerGlobalReceiver(JJK.MIRACLE_STATE_TYPE, (payload, context) ->
				context.client().execute(() -> AbilityHotbarHud.setMiracles(payload.count())));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AbilityHotbarHud.clear());
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			AbilityHotbarHud.tick();
			for (int slot = 0; slot < USE_ABILITIES.length; slot++) {
				while (USE_ABILITIES[slot].consumeClick()) {
					if (client.player != null && client.gui.screen() == null && client.getConnection() != null
							&& ClientPlayNetworking.canSend(JJK.USE_ABILITY_TYPE)) {
						ClientPlayNetworking.send(new JJK.UseAbilityPayload(slot));
					}
				}
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, JJK.id("ability_hotbar"),
				(graphics, deltaTracker) -> AbilityHotbarHud.render(graphics));
	}

	public static Component abilityKeyLabel(int slot) {
		if (slot < 0 || slot >= USE_ABILITIES.length) return Component.empty();
		return USE_ABILITIES[slot].getTranslatedKeyMessage();
	}
}
