package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChosoTechnique {
	private static final int BLOOD_CAPACITY = 20;
	private static final int BLOOD_CONVERSION_INTERVAL = 100;
	private static final int PIERCING_BLOOD_COOLDOWN = 160;
	private static final int SUPERNOVA_COOLDOWN = 400;
	private static final int SUPERNOVA_LIFETIME = 500;
	private static final int SUPERNOVA_INTERVAL = 40;
	private static final ThreadLocal<LivingEntity> APPLYING_REDUCED_DAMAGE = new ThreadLocal<>();
	private static final Map<UUID, PiercingCharge> PIERCING_CHARGES = new HashMap<>();
	private static final Map<UUID, Integer> BLOOD_RESERVES = new HashMap<>();
	private static final Map<UUID, Long> NEXT_BLOOD_CONVERSION = new HashMap<>();
	private static final Map<UUID, Supernova> SUPERNOVAS = new HashMap<>();

	private static final int[] PIERCING_HOLD_TICKS = {0, 20, 40, 60};
	private static final int[] PIERCING_CE_COST = {10, 15, 20, 25};
	private static final int[] PIERCING_DAMAGE = {4, 6, 8, 10};
	private static final double[] PIERCING_RANGE = {10.0, 15.0, 20.0, 30.0};

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("choso"), Component.literal("Choso"),
			Component.literal("Convert cursed energy into blood, then unleash high-speed blood attacks."),
			Component.literal("60 CE. Blood Conversion automatically turns 1 CE into 1 stored blood unit every five seconds, up to 20 units; it replaces the need for blood bags. Blood Hardening halves incoming damage below 6 health by spending one stored blood unit per hit. Piercing Blood charges up to three seconds for a faster, longer, more damaging shot. Supernova creates three blood orbs that detonate one at a time."),
			60,
			java.util.List.of(
					new Ability(JJK.id("piercing_blood"), Component.literal("Piercing Blood"),
							Component.literal("Hold to charge, release to fire. Tiers (damage/range/hold/CE): 4/10/0s/10, 6/15/1s/15, 8/20/2s/20, 10/30/3s/25. 8-second cooldown."),
							Items.REDSTONE, 0, 0, player -> true, Component.empty(),
							player -> { }, TechniqueVfx::chosoCharge, null),
					new Ability(JJK.id("supernova"), Component.literal("Supernova"),
							Component.literal("Activate to create three blood orbs (25 CE). Reactivate every two seconds to detonate one orb for 3 damage nearby. Orbs last 25 seconds; cooldown begins after all are used."),
							Items.FIRE_CHARGE, 0, 0, player -> true, Component.empty(),
							player -> { }, TechniqueVfx::chosoCharge, null)),
			player -> { });

	private ChosoTechnique() { }

	public static void pressPiercingBlood(ServerPlayer player) {
		if (!isChoso(player) || JJK.isTechniqueDisabled(player) || PIERCING_CHARGES.containsKey(player.getUUID())) return;
		int remaining = JJK.cooldownRemaining(player, JJK.id("piercing_blood"));
		if (remaining > 0) {
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
					new JJK.CooldownPayload(0, remaining));
			return;
		}
		if (player.getAttachedOrCreate(JJK.CURSED_ENERGY) < PIERCING_CE_COST[0]) {
			player.sendSystemMessage(Component.literal("Piercing Blood requires at least 10 CE."), true);
			return;
		}
		long now = player.level().getServer().getTickCount();
		PIERCING_CHARGES.put(player.getUUID(), new PiercingCharge(now));
		player.sendSystemMessage(Component.literal("Piercing Blood charging. Release to fire."), true);
	}

	public static void releasePiercingBlood(ServerPlayer player) {
		PiercingCharge charge = PIERCING_CHARGES.remove(player.getUUID());
		if (charge == null || !isChoso(player) || JJK.isTechniqueDisabled(player)) return;
		int elapsed = (int) (player.level().getServer().getTickCount() - charge.startedAt());
		int tier = Math.min(PIERCING_HOLD_TICKS.length,
				1 + Math.max(0, elapsed) / 20);
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		while (tier > 0 && energy < PIERCING_CE_COST[tier - 1]) tier--;
		if (tier == 0) {
			player.sendSystemMessage(Component.literal("Not enough CE to fire Piercing Blood."), true);
			return;
		}
		JJK.setCursedEnergy(player, energy - PIERCING_CE_COST[tier - 1], TECHNIQUE.maxCursedEnergy());
		firePiercingBlood(player, PIERCING_DAMAGE[tier - 1], PIERCING_RANGE[tier - 1]);
		JJK.setCustomCooldown(player, JJK.id("piercing_blood"), 0, PIERCING_BLOOD_COOLDOWN);
	}

	static boolean activateSupernova(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		Supernova active = SUPERNOVAS.get(player.getUUID());
		if (active == null) {
			int remaining = JJK.cooldownRemaining(player, JJK.id("supernova"));
			if (remaining > 0) {
				net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
						new JJK.CooldownPayload(1, remaining));
				player.sendSystemMessage(Component.literal("Supernova is still recharging."), true);
				return false;
			}
			int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
			if (energy < 25) {
				player.sendSystemMessage(Component.literal("Supernova needs 25 CE; you have " + energy + "."), true);
				return false;
			}
			JJK.setCursedEnergy(player, energy - 25, TECHNIQUE.maxCursedEnergy());
			SUPERNOVAS.put(player.getUUID(), new Supernova(tick, 3, tick + SUPERNOVA_INTERVAL));
			player.sendSystemMessage(Component.literal("Supernova: three blood orbs formed. Activate again to detonate an orb."), true);
			return true;
		}
		if (tick < active.nextDetonationAt()) {
			player.sendSystemMessage(Component.literal("Wait before detonating the next Supernova orb."), true);
			return false;
		}

		int detonated = 3 - active.orbsRemaining();
		Vec3 center = orbPosition(player, tick, detonated);
		ServerLevel level = player.level();
		level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, center.x, center.y, center.z,
				1, 0, 0, 0, 0);
		level.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR,
				center.x, center.y, center.z, 12, 0.6, 0.6, 0.6, 0.08);
		Set<UUID> affected = new HashSet<>();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				new AABB(center, center).inflate(2.0),
				entity -> entity != player && entity.isAlive() && entity.distanceToSqr(center) <= 4.0)) {
			if (affected.add(target.getUUID())) target.hurtServer(level, player.damageSources().magic(), 3.0f);
		}
		int remainingOrbs = active.orbsRemaining() - 1;
		if (remainingOrbs <= 0) {
			SUPERNOVAS.remove(player.getUUID());
			JJK.setCustomCooldown(player, JJK.id("supernova"), 1, SUPERNOVA_COOLDOWN);
			player.sendSystemMessage(Component.literal("Supernova complete. Recharging for 20 seconds."), true);
		} else {
			SUPERNOVAS.put(player.getUUID(), new Supernova(active.createdAt(), remainingOrbs, tick + SUPERNOVA_INTERVAL));
			player.sendSystemMessage(Component.literal("Supernova orb detonated. " + remainingOrbs + " remain."), true);
		}
		return true;
	}

	public static void tickServer(MinecraftServer server, long tick) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!isChoso(player) || JJK.isTechniqueDisabled(player)) continue;
			tickBloodConversion(player, tick);
			tickPiercingCharge(player, tick);
			tickSupernova(player, tick);
		}
	}

	private static void tickBloodConversion(ServerPlayer player, long tick) {
		UUID id = player.getUUID();
		int blood = BLOOD_RESERVES.getOrDefault(id, 0);
		if (blood >= BLOOD_CAPACITY) return;
		Long nextConversion = NEXT_BLOOD_CONVERSION.get(id);
		if (nextConversion == null) {
			NEXT_BLOOD_CONVERSION.put(id, tick + BLOOD_CONVERSION_INTERVAL);
			return;
		}
		if (tick < nextConversion) return;
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		if (energy <= 0) return;
		JJK.setCursedEnergy(player, energy - 1, TECHNIQUE.maxCursedEnergy());
		BLOOD_RESERVES.put(id, blood + 1);
		NEXT_BLOOD_CONVERSION.put(id, tick + BLOOD_CONVERSION_INTERVAL);
		player.sendSystemMessage(Component.literal("Blood reserve: " + (blood + 1) + "/" + BLOOD_CAPACITY + "."), true);
	}

	private static void tickPiercingCharge(ServerPlayer player, long tick) {
		PiercingCharge charge = PIERCING_CHARGES.get(player.getUUID());
		if (charge == null) return;
		if (!isChoso(player) || JJK.isTechniqueDisabled(player) || !player.isAlive()) {
			PIERCING_CHARGES.remove(player.getUUID());
			return;
		}
		if ((tick - charge.startedAt()) % 20L == 0L) TechniqueVfx.chosoCharge(player);
	}

	private static void tickSupernova(ServerPlayer player, long tick) {
		Supernova active = SUPERNOVAS.get(player.getUUID());
		if (active == null) return;
		if (!isChoso(player) || JJK.isTechniqueDisabled(player) || !player.isAlive()
				|| tick >= active.createdAt() + SUPERNOVA_LIFETIME) {
			SUPERNOVAS.remove(player.getUUID());
			if (active.orbsRemaining() > 0 && isChoso(player) && player.isAlive()) {
				JJK.setCustomCooldown(player, JJK.id("supernova"), 1, SUPERNOVA_COOLDOWN);
				player.sendSystemMessage(Component.literal("Unused Supernova orbs faded. Recharging for 20 seconds."), true);
			}
			return;
		}
		for (int orb = 0; orb < active.orbsRemaining(); orb++) {
			Vec3 position = orbPosition(player, tick, orb);
			((ServerLevel) player.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.DRIPPING_DRIPSTONE_WATER,
					position.x, position.y, position.z, 2, 0.08, 0.08, 0.08, 0.01);
			((ServerLevel) player.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
					position.x, position.y, position.z, 1, 0.03, 0.03, 0.03, 0.01);
		}
	}

	private static Vec3 orbPosition(ServerPlayer player, long tick, int index) {
		double angle = tick * 0.08 + index * Math.PI * 2.0 / 3.0;
		return player.position().add(Math.cos(angle) * 1.1, 1.0 + Math.sin(angle * 2.0) * 0.2,
				Math.sin(angle) * 1.1);
	}

	private static void firePiercingBlood(ServerPlayer player, float damage, double range) {
		Vec3 start = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 end = start.add(direction.scale(range));
		LivingEntity target = player.level().getEntitiesOfClass(LivingEntity.class,
				new AABB(start, end).inflate(0.65),
				entity -> entity != player && entity.isAlive() && player.hasLineOfSight(entity))
				.stream()
				.filter(entity -> segmentIntersects(entity.getBoundingBox().inflate(0.15), start, end))
				.min((first, second) -> Double.compare(first.getBoundingBox().getCenter().distanceToSqr(start),
						second.getBoundingBox().getCenter().distanceToSqr(start))).orElse(null);
		Vec3 beamEnd = target == null ? end : target.getBoundingBox().getCenter();
		TechniqueVfx.piercingBlood((ServerLevel) player.level(), start, beamEnd);
		if (target != null) target.hurtServer((ServerLevel) player.level(), player.damageSources().playerAttack(player), damage);
		player.sendSystemMessage(Component.literal("Piercing Blood fired: " + (int) damage + " damage, "
				+ (int) range + "-block range."), true);
	}

	private static boolean segmentIntersects(AABB box, Vec3 start, Vec3 end) {
		return box.clip(start, end).isPresent();
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (!(victim instanceof ServerPlayer player) || amount <= 0 || !isChoso(player)
				|| JJK.isTechniqueDisabled(player) || player.getHealth() >= 6.0f
				|| BLOOD_RESERVES.getOrDefault(player.getUUID(), 0) <= 0
				|| APPLYING_REDUCED_DAMAGE.get() == victim) return true;
		APPLYING_REDUCED_DAMAGE.set(victim);
		boolean successful;
		try {
			successful = victim.hurtServer((ServerLevel) victim.level(), source, amount * 0.5f);
		} finally {
			APPLYING_REDUCED_DAMAGE.remove();
		}
		if (successful) {
			BLOOD_RESERVES.computeIfPresent(player.getUUID(), (id, blood) -> blood <= 1 ? null : blood - 1);
			player.sendSystemMessage(Component.literal("Blood Hardening reduced the hit. Blood remaining: "
					+ BLOOD_RESERVES.getOrDefault(player.getUUID(), 0) + "."), true);
		}
		return false;
	}

	static void clear(ServerPlayer player) {
		UUID id = player.getUUID();
		PIERCING_CHARGES.remove(id);
		BLOOD_RESERVES.remove(id);
		NEXT_BLOOD_CONVERSION.remove(id);
		SUPERNOVAS.remove(id);
	}

	private static boolean isChoso(ServerPlayer player) {
		return player.isAlive() && TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private record PiercingCharge(long startedAt) { }
	private record Supernova(long createdAt, int orbsRemaining, long nextDetonationAt) { }
}
