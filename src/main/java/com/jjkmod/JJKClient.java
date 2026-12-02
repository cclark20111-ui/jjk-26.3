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
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class JJKClient implements ClientModInitializer {
	private static final KeyMapping[] USE_ABILITIES = {
			registerAbilityKey("key.jjk.ability_1", 82),
			registerAbilityKey("key.jjk.ability_2", 70),
			registerAbilityKey("key.jjk.ability_3", 71)
	};
	private static final boolean[] WAS_DOWN = new boolean[USE_ABILITIES.length];
	private static final Map<UUID, GlowState> PERCEPTION_GLOW = new HashMap<>();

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

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			clearPerceptionGlow();
			AbilityHotbarHud.clear();
			java.util.Arrays.fill(WAS_DOWN, false);
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			AbilityHotbarHud.tick();
			tickEnhancedPerception(client);
			for (int slot = 0; slot < USE_ABILITIES.length; slot++) {
				boolean down = USE_ABILITIES[slot].isDown();
				boolean chargeKey = slot == 0
						&& (AbilityHotbarHud.isRyuTechnique() || AbilityHotbarHud.isChosoTechnique());
				if (chargeKey) {
					if (down && !WAS_DOWN[slot] && client.gui.screen() == null) sendAbilityInput(client, slot, JJK.ABILITY_INPUT_PRESS);
					if (!down && WAS_DOWN[slot]) sendAbilityInput(client, slot, JJK.ABILITY_INPUT_RELEASE);
					while (USE_ABILITIES[slot].consumeClick()) { }
				} else {
					if (slot == 0 && !down && WAS_DOWN[slot]) sendAbilityInput(client, slot, JJK.ABILITY_INPUT_RELEASE);
					while (USE_ABILITIES[slot].consumeClick()) {
						if (client.gui.screen() == null) sendAbilityInput(client, slot, JJK.ABILITY_INPUT_CLICK);
					}
				}
				WAS_DOWN[slot] = down;
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, JJK.id("ability_hotbar"),
				(graphics, deltaTracker) -> AbilityHotbarHud.render(graphics));
	}

	private static void tickEnhancedPerception(Minecraft client) {
		if (client.player == null || client.level == null || !AbilityHotbarHud.isGojoTechnique()) {
			clearPerceptionGlow();
			return;
		}

		Set<UUID> visible = new HashSet<>();
		for (Entity entity : client.level.getEntitiesOfClass(Entity.class,
				client.player.getBoundingBox().inflate(50.0), candidate -> candidate != client.player
						&& candidate.isAlive() && candidate.distanceToSqr(client.player) <= 2500.0)) {
			visible.add(entity.getUUID());
			PERCEPTION_GLOW.computeIfAbsent(entity.getUUID(), ignored -> new GlowState(entity, entity.hasGlowingTag()));
			entity.setGlowingTag(true);
		}

		PERCEPTION_GLOW.entrySet().removeIf(entry -> {
			if (visible.contains(entry.getKey())) return false;
			GlowState glow = entry.getValue();
			glow.entity().setGlowingTag(glow.wasGlowing());
			return true;
		});
	}

	private static void clearPerceptionGlow() {
		for (GlowState glow : PERCEPTION_GLOW.values()) {
			glow.entity().setGlowingTag(glow.wasGlowing());
		}
		PERCEPTION_GLOW.clear();
	}

	private record GlowState(Entity entity, boolean wasGlowing) { }

	private static void sendAbilityInput(Minecraft client, int slot, int input) {
		if (client.player != null && client.getConnection() != null
				&& ClientPlayNetworking.canSend(JJK.USE_ABILITY_TYPE)) {
			ClientPlayNetworking.send(new JJK.UseAbilityPayload(slot, input));
		}
	}

	public static Component abilityKeyLabel(int slot) {
		if (slot < 0 || slot >= USE_ABILITIES.length) return Component.empty();
		return USE_ABILITIES[slot].getTranslatedKeyMessage();
	}
}
