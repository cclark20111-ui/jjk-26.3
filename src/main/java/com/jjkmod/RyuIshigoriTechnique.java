package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RyuIshigoriTechnique {
	private static final int[] HOLD_TICKS = {0, 30, 60, 90, 120};
	private static final int[] CE_COST = {5, 10, 15, 20, 25};
	private static final int[] COOLDOWN_TICKS = {20, 100, 160, 240, 400};
	private static final float[] DAMAGE = {2.0f, 4.0f, 12.0f, 16.0f, 18.0f};
	private static final double[] RANGE = {10.0, 20.0, 30.0, 40.0, 50.0};
	private static final double SCATTER_RANGE = 20.0;
	private static final Map<UUID, BlastCharge> BLAST_CHARGES = new HashMap<>();
	private static final Map<UUID, ScatterSequence> SCATTER_SEQUENCES = new HashMap<>();

	private static final net.minecraft.resources.Identifier GRANITE_BLAST = JJK.id("granite_blast");

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("ryu_ishigori"), Component.literal("Ryu Ishigori"),
			Component.literal("A high-output cursed energy technique built around powerful beams."),
			Component.literal("65 CE. Passive: when below 5 CE, gain Strength I while CE regenerates 10% more slowly."),
			65,
			List.of(
					new Ability(GRANITE_BLAST, Component.literal("Granite Blast"),
							Component.literal("Hold the key to charge and release to fire. Hold for up to 6 seconds to reach the strongest tier. Tiers: 2 damage/10 blocks/0 seconds/5 CE/1 second cooldown; 4/20/1.5/10/5; 12/30/3/15/8; 16/40/4.5/20/12; 18/50/6/25/20. CE is charged only when you fire. Slowness IV applies while charging; taking damage cancels the shot without spending CE."),
							Items.BEACON, 5, 400, player -> !BLAST_CHARGES.containsKey(player.getUUID()), Component.empty(),
							RyuIshigoriTechnique::pressGraniteBlast, TechniqueVfx::graniteCharge,
							RyuIshigoriTechnique::releaseGraniteBlast),
					new Ability(JJK.id("granite_scatter"), Component.literal("Granite Scatter"),
							Component.literal("Fire 3 consecutive blasts. Each hit deals 3 damage and increases knockback by 20%. Costs 30 CE; 10 second cooldown."),
							Items.PRISMARINE_SHARD, 30, 200, player -> true, Component.empty(),
							RyuIshigoriTechnique::startScatter, TechniqueVfx::graniteCharge, null)),
			RyuIshigoriTechnique::applyPassive);

	private RyuIshigoriTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		if (isExhausted(player)) {
			player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 25, 0, true, false, false));
		} else {
			player.removeEffect(MobEffects.STRENGTH);
		}
		tickBlastCharge(player);
		tickScatter(player);
	}

	static boolean isExhausted(ServerPlayer player) {
		return isRyu(player) && player.getAttachedOrCreate(JJK.CURSED_ENERGY) < CE_COST[0];
	}

	static int regenerationInterval(ServerPlayer player) {
		return isExhausted(player) ? 22 : 20;
	}

	static void pressGraniteBlast(ServerPlayer player) {
		if (!isRyu(player) || JJK.isTechniqueDisabled(player) || BLAST_CHARGES.containsKey(player.getUUID())) return;
		int remaining = JJK.cooldownRemaining(player, GRANITE_BLAST);
		if (remaining > 0) {
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
					new JJK.CooldownPayload(0, remaining));
			return;
		}
		long now = player.level().getServer().getTickCount();
		BLAST_CHARGES.put(player.getUUID(), new BlastCharge(now));
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 3, 3, true, false, false));
		TechniqueVfx.graniteCharge(player);
		player.sendSystemMessage(Component.literal("Granite Blast charging. Release to fire; CE is spent when the shot fires."), true);
	}

	static void releaseGraniteBlast(ServerPlayer player) {
		BlastCharge charge = BLAST_CHARGES.remove(player.getUUID());
		if (charge == null) return;
		player.removeEffect(MobEffects.SLOWNESS);
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		int firedTier = charge.tier;
		while (firedTier > 0 && energy < CE_COST[firedTier - 1]) firedTier--;
		if (firedTier == 0) {
			player.sendSystemMessage(Component.literal("Not enough CE to fire Granite Blast (need at least 5)."), true);
			return;
		}
		JJK.setCursedEnergy(player, energy - CE_COST[firedTier - 1], TECHNIQUE.maxCursedEnergy());
		fireGraniteBlast(player, DAMAGE[firedTier - 1], RANGE[firedTier - 1]);
		JJK.setCustomCooldown(player, GRANITE_BLAST, 0, COOLDOWN_TICKS[firedTier - 1]);
	}

	private static void tickBlastCharge(ServerPlayer player) {
		BlastCharge charge = BLAST_CHARGES.get(player.getUUID());
		if (charge == null) return;
		if (!player.isAlive() || !isRyu(player) || JJK.isTechniqueDisabled(player)) {
			cancelBlastCharge(player);
			return;
		}
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 3, 3, true, false, false));
		long elapsed = player.level().getServer().getTickCount() - charge.startedAt;
		while (charge.tier < HOLD_TICKS.length && elapsed >= HOLD_TICKS[charge.tier]) charge.tier++;
	}

	private static void cancelBlastCharge(ServerPlayer player) {
		if (BLAST_CHARGES.remove(player.getUUID()) == null) return;
		player.removeEffect(MobEffects.SLOWNESS);
		JJK.clearActiveMode(player, GRANITE_BLAST);
		player.sendSystemMessage(Component.literal("Granite Blast interrupted. No CE was spent."), true);
	}

	private static void startScatter(ServerPlayer player) {
		SCATTER_SEQUENCES.put(player.getUUID(), new ScatterSequence(player.level().getServer().getTickCount()));
		player.sendSystemMessage(Component.literal("Granite Scatter!"), true);
	}

	private static void tickScatter(ServerPlayer player) {
		ScatterSequence sequence = SCATTER_SEQUENCES.get(player.getUUID());
		if (sequence == null) return;
		long tick = player.level().getServer().getTickCount();
		if (!player.isAlive() || !isRyu(player) || JJK.isTechniqueDisabled(player)) {
			SCATTER_SEQUENCES.remove(player.getUUID());
			return;
		}
		if (tick < sequence.nextShotAt) return;
		fireGraniteBlast(player, 3.0f, SCATTER_RANGE);
		sequence.shotsFired++;
		if (sequence.shotsFired >= 3) SCATTER_SEQUENCES.remove(player.getUUID());
		else sequence.nextShotAt = tick + 5L;
	}

	private static void fireGraniteBlast(ServerPlayer player, float damage, double range) {
		Vec3 start = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 end = start.add(direction.scale(range));
		LivingEntity target = player.level().getEntitiesOfClass(LivingEntity.class,
				new AABB(start, end).inflate(0.8),
				entity -> entity != player && entity.isAlive() && player.hasLineOfSight(entity))
			.stream()
			.filter(entity -> segmentIntersects(entity.getBoundingBox().inflate(0.15), start, end))
			.min((first, second) -> Double.compare(first.getBoundingBox().getCenter().distanceToSqr(start),
					second.getBoundingBox().getCenter().distanceToSqr(start))).orElse(null);
		Vec3 beamEnd = target == null ? end : target.getBoundingBox().getCenter();
		TechniqueVfx.graniteBlast(player.level(), start, beamEnd);
		if (target == null) return;
		target.hurtServer(player.level(), player.damageSources().playerAttack(player), damage);
		if (target.isAlive() && damage == 3.0f) target.setDeltaMovement(target.getDeltaMovement().scale(1.2));
	}

	private static boolean segmentIntersects(AABB box, Vec3 start, Vec3 end) {
		Vec3 delta = end.subtract(start);
		double[] origin = {start.x, start.y, start.z};
		double[] direction = {delta.x, delta.y, delta.z};
		double[] minimum = {box.minX, box.minY, box.minZ};
		double[] maximum = {box.maxX, box.maxY, box.maxZ};
		double near = 0.0;
		double far = 1.0;
		for (int axis = 0; axis < 3; axis++) {
			if (Math.abs(direction[axis]) < 1.0E-9) {
				if (origin[axis] < minimum[axis] || origin[axis] > maximum[axis]) return false;
				continue;
			}
			double first = (minimum[axis] - origin[axis]) / direction[axis];
			double second = (maximum[axis] - origin[axis]) / direction[axis];
			if (first > second) {
				double swap = first;
				first = second;
				second = swap;
			}
			near = Math.max(near, first);
			far = Math.min(far, second);
			if (near > far) return false;
		}
		return far >= 0.0 && near <= 1.0;
	}

	static void afterDamage(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source,
			float baseDamage, float damageTaken, boolean blocked) {
		if (victim instanceof ServerPlayer player && damageTaken > 0 && !blocked
				&& BLAST_CHARGES.containsKey(player.getUUID())) {
			cancelBlastCharge(player);
		}
	}

	static void clear(ServerPlayer player) {
		cancelBlastCharge(player);
		SCATTER_SEQUENCES.remove(player.getUUID());
		player.removeEffect(MobEffects.STRENGTH);
	}

	private static boolean isRyu(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private static final class BlastCharge {
		private final long startedAt;
		private int tier = 1;
		private BlastCharge(long startedAt) { this.startedAt = startedAt; }
	}

	private static final class ScatterSequence {
		private int shotsFired;
		private long nextShotAt;
		private ScatterSequence(long firstShotAt) { nextShotAt = firstShotAt; }
	}
}
