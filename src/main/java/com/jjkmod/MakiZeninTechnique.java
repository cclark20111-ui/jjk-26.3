package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.HashMap;
import java.util.UUID;

public final class MakiZeninTechnique {
	private static final int EVASION_DURATION_TICKS = 10;
	private static final int EVASION_COOLDOWN_TICKS = 60;
	private static final int AIR_STEP_COOLDOWN_TICKS = 120;
	private static final Map<UUID, Long> PERFECT_EVASIONS = new HashMap<>();
	private static final Map<Mob, PerceptionState> IMPAIRED_PERCEPTION = new WeakHashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("maki_zenin"), Component.literal("Maki Zenin"),
			Component.literal("Heavenly Restriction grants speed, resilience, heightened senses, and exceptional reflexes."),
			Component.literal("0 CE. Heavenly Restriction: permanent Speed I and Resistance I. Impaired Perception: hostile mobs have a 40% chance to lose sight of you. Reflex: 40% chance to dodge projectiles."),
			0,
			List.of(
					new Ability(JJK.id("perfect_evasion"), Component.literal("Perfect Evasion"),
							Component.literal("Automatically dodge all damage for 0.5 seconds. Costs no CE; 3 second cooldown."),
							Items.SHIELD, 0, EVASION_COOLDOWN_TICKS, player -> true, Component.empty(),
							MakiZeninTechnique::activatePerfectEvasion, TechniqueVfx::makiDodge, null),
					new Ability(JJK.id("air_step"), Component.literal("Air Step"),
							Component.literal("Jump again while airborne. Costs no CE; 6 second cooldown."),
							Items.WIND_CHARGE, 0, AIR_STEP_COOLDOWN_TICKS,
							player -> !player.onGround() && !player.isFallFlying() && !player.isPassenger(),
							Component.literal("Air Step can only be used while airborne."),
							MakiZeninTechnique::airStep, TechniqueVfx::makiAirStep, null)),
			MakiZeninTechnique::applyPassive);

	private MakiZeninTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 0, true, false, false));
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 40, 0, true, false, false));
		tickImpairedPerception(player);
	}

	private static void activatePerfectEvasion(ServerPlayer player) {
		long expiresAt = player.level().getServer().getTickCount() + EVASION_DURATION_TICKS;
		PERFECT_EVASIONS.put(player.getUUID(), expiresAt);
		player.sendSystemMessage(Component.literal("Perfect Evasion active for 0.5 seconds."), true);
	}

	private static void airStep(ServerPlayer player) {
		Vec3 velocity = player.getDeltaMovement();
		player.setDeltaMovement(velocity.x, Math.max(0.85, velocity.y), velocity.z);
		player.fallDistance = 0.0f;
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
		player.sendSystemMessage(Component.literal("Air Step!"), true);
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (!(victim instanceof ServerPlayer player) || amount <= 0.0f || !isMaki(player)) return true;

		long tick = player.level().getServer().getTickCount();
		Long evasionExpiresAt = PERFECT_EVASIONS.get(player.getUUID());
		if (evasionExpiresAt != null) {
			if (tick < evasionExpiresAt) {
				TechniqueVfx.makiDodge(player);
				return false;
			}
			PERFECT_EVASIONS.remove(player.getUUID());
		}

		if (source.getDirectEntity() instanceof Projectile && player.getRandom().nextFloat() < 0.4f) {
			TechniqueVfx.makiDodge(player);
			return false;
		}
		return true;
	}

	private static void tickImpairedPerception(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		AABB area = player.getBoundingBox().inflate(32.0);
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area,
				candidate -> candidate instanceof Enemy && candidate.isAlive() && candidate.getTarget() == player)) {
			PerceptionState previous = IMPAIRED_PERCEPTION.get(mob);
			if (previous != null && previous.hiddenUntil() > tick) {
				mob.setTarget(null);
				continue;
			}
			if (previous != null && tick - previous.lastRoll() < 40L) continue;

			if (player.getRandom().nextFloat() < 0.4f) {
				IMPAIRED_PERCEPTION.put(mob, new PerceptionState(tick, tick + 40L));
				mob.setTarget(null);
			} else {
				IMPAIRED_PERCEPTION.put(mob, new PerceptionState(tick, 0L));
			}
		}
	}

	static boolean isMaki(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	static void clear(ServerPlayer player) {
		PERFECT_EVASIONS.remove(player.getUUID());
	}

	private record PerceptionState(long lastRoll, long hiddenUntil) { }
}
