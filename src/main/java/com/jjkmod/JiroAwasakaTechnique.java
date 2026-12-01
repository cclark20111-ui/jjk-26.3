package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class JiroAwasakaTechnique {
	private static final Map<UUID, Boolean> INVERSE_ACTIVE = new HashMap<>();
	private static final Map<UUID, Boolean> STORED_FORCE_READY = new HashMap<>();
	private static final Map<UUID, Float> STORED_FORCE = new HashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_STORED_FORCE = ThreadLocal.withInitial(() -> false);

	private static final net.minecraft.resources.Identifier TOGGLE = JJK.id("inverse_threshold_toggle");

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("jiro_awasaka"), Component.literal("Jiro Awasaka"),
			Component.literal("A technique that reverses damage and turns received force into an attack."),
			Component.literal("45 CE. Passive: Inverse Threshold, toggleable to reverse incoming damage according to its damage scale."),
			45,
			List.of(
					new Ability(TOGGLE, Component.literal("Inverse Threshold Toggle"),
							Component.literal("Toggle Inverse Threshold on or off. When on, incoming damage from 1–10 HP is converted by the damage scale in the README; other damage is unchanged. Costs 0 CE; 3 second cooldown."),
							Items.COMPARATOR, 0, 60, player -> true, Component.empty(),
							JiroAwasakaTechnique::enableInverseThreshold, TechniqueVfx::inverseThreshold,
							JiroAwasakaTechnique::disableInverseThreshold),
					new Ability(JJK.id("stored_reverse_force"), Component.literal("Stored Reverse Force"),
							Component.literal("Your next damaging hit is reduced by half, and the other half is stored as bonus damage for your next direct melee attack. The incoming hit still damages you. Costs 30 CE; 17 second cooldown."),
							Items.IRON_INGOT, 30, 340, player -> !STORED_FORCE_READY.containsKey(player.getUUID())
								&& !STORED_FORCE.containsKey(player.getUUID()), Component.empty(),
							JiroAwasakaTechnique::armStoredForce, TechniqueVfx::inverseThreshold, null)),
			JiroAwasakaTechnique::applyPassive);

	private JiroAwasakaTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		// The passive is applied from the AFTER_DAMAGE hook when the toggle is on.
	}

	private static void enableInverseThreshold(ServerPlayer player) {
		INVERSE_ACTIVE.put(player.getUUID(), true);
		player.sendSystemMessage(Component.literal("Inverse Threshold enabled."), true);
	}

	private static void disableInverseThreshold(ServerPlayer player) {
		INVERSE_ACTIVE.remove(player.getUUID());
		player.sendSystemMessage(Component.literal("Inverse Threshold disabled."), true);
	}

	private static void armStoredForce(ServerPlayer player) {
		STORED_FORCE_READY.put(player.getUUID(), true);
		player.sendSystemMessage(Component.literal("Stored Reverse Force ready: receive a hit, then land a melee attack."), true);
	}

	static void clear(ServerPlayer player) {
		UUID id = player.getUUID();
		INVERSE_ACTIVE.remove(id);
		STORED_FORCE_READY.remove(id);
		STORED_FORCE.remove(id);
	}

	static boolean preventLethalInvertedDamage(LivingEntity victim,
			net.minecraft.world.damagesource.DamageSource source, float damage) {
		return !(victim instanceof ServerPlayer player && isJiro(player) && !JJK.isTechniqueDisabled(player)
				&& INVERSE_ACTIVE.containsKey(player.getUUID()) && invertDamage(damage) < damage);
	}

	static void afterDamage(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source,
			float baseDamage, float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0) return;

		ServerPlayer adjustedPlayer = null;
		if (victim instanceof ServerPlayer player && isJiro(player) && !JJK.isTechniqueDisabled(player)) {
			float actualDamage = damageTaken;
			if (INVERSE_ACTIVE.containsKey(player.getUUID())) {
				float invertedDamage = invertDamage(actualDamage);
				if (invertedDamage != actualDamage) {
					player.setHealth(Math.max(0.0f, player.getHealth() + actualDamage - invertedDamage));
					actualDamage = invertedDamage;
					adjustedPlayer = player;
				}
			}
			if (!APPLYING_STORED_FORCE.get() && STORED_FORCE_READY.remove(player.getUUID()) != null) {
				float stored = actualDamage * 0.5f;
				player.heal(stored);
				STORED_FORCE.put(player.getUUID(), stored);
				player.sendSystemMessage(Component.literal("Stored Reverse Force captured. Land a melee hit to release it."), true);
			}
		}

		if (!APPLYING_STORED_FORCE.get() && source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& isJiro(attacker) && !JJK.isTechniqueDisabled(attacker)) {
			Float stored = STORED_FORCE.remove(attacker.getUUID());
			if (stored != null && stored > 0.0f && victim != attacker) {
				APPLYING_STORED_FORCE.set(true);
				try {
					victim.hurtServer(attacker.level(), attacker.damageSources().playerAttack(attacker), stored);
				} finally {
					APPLYING_STORED_FORCE.set(false);
				}
				attacker.sendSystemMessage(Component.literal("Stored Reverse Force released!"), true);
			}
		}
		if (adjustedPlayer != null && adjustedPlayer.getHealth() <= 0.0f) {
			adjustedPlayer.die(source);
		}
	}

	private static boolean isJiro(ServerPlayer player) {
		return JJK.id("jiro_awasaka").toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private static float invertDamage(float damage) {
		int wholeDamage = Math.round(damage);
		if (Math.abs(damage - wholeDamage) > 0.001f) return damage;
		return switch (wholeDamage) {
			case 1, 2 -> wholeDamage;
			case 3 -> 8.0f;
			case 4 -> 7.0f;
			case 5 -> 6.0f;
			case 6 -> 5.0f;
			case 7 -> 4.0f;
			case 8 -> 3.0f;
			case 9 -> 2.0f;
			case 10 -> 1.0f;
			default -> damage;
		};
	}
}
