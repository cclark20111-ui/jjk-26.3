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
			Component.literal("40 CE. Passive: when below 5 CE, gain Strength I while CE regenerates 10% more slowly."),
			40,
			List.of(
					new Ability(GRANITE_BLAST, Component.literal("Granite Blast"),
							Component.literal("Press to charge, then press again to fire; holding for 6 seconds fires automatically. Tiers: 2 damage/10 blocks/0 seconds/5 CE/1 second cooldown; 4/20/1.5/10/5; 12/30/3/15/8; 16/40/4.5/20/12; 18/50/6/25/20. Slowness IV applies while charging. Taking damage cancels the shot, but CE already spent stays spent."),
							Items.BEACON, 5, 0, player -> !BLAST_CHARGES.containsKey(player.getUUID()), Component.empty(),
							RyuIshigoriTechnique::startBlastCharge, TechniqueVfx::graniteCharge,
							RyuIshigoriTechnique::releaseBlastCharge),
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

	private static void startBlastCharge(ServerPlayer player) {
		long now = player.level().getServer().getTickCount();
		BLAST_CHARGES.put(player.getUUID(), new BlastCharge(now));
		player.sendSystemMessage(Component.literal("Granite Blast charging. Press the ability again to fire."), true);
	}

	private static void releaseBlastCharge(ServerPlayer player) {
		BlastCharge charge = BLAST_CHARGES.remove(player.getUUID());
		if (charge == null) return;
		player.removeEffect(MobEffects.SLOWNESS);
		fireGraniteBlast(player, DAMAGE[charge.tier - 1], RANGE[charge.tier - 1]);
		JJK.setCustomCooldown(player, GRANITE_BLAST, 0, COOLDOWN_TICKS[charge.tier - 1]);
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
		int currentEnergy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		while (charge.tier < HOLD_TICKS.length && elapsed >= HOLD_TICKS[charge.tier]
				&& currentEnergy >= CE_COST[0]) {
			currentEnergy -= CE_COST[0];
			charge.tier++;
			JJK.setCursedEnergy(player, currentEnergy,
					TechniqueRegistry.RYU_ISHIGORI.maxCursedEnergy());
			if (isExhausted(player)) player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 25, 0, true, false, false));
		}
		if (elapsed >= HOLD_TICKS[HOLD_TICKS.length - 1]) {
			JJK.clearActiveMode(player, GRANITE_BLAST);
			releaseBlastCharge(player);
		}
	}

	private static void cancelBlastCharge(ServerPlayer player) {
		if (BLAST_CHARGES.remove(player.getUUID()) == null) return;
		player.removeEffect(MobEffects.SLOWNESS);
		JJK.clearActiveMode(player, GRANITE_BLAST);
		player.sendSystemMessage(Component.literal("Granite Blast interrupted. CE already spent was not refunded."), true);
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
			.filter(entity -> {
				Vec3 toTarget = entity.getBoundingBox().getCenter().subtract(start);
				double along = toTarget.dot(direction);
				return along >= 0.0 && along <= range
						&& toTarget.distanceToSqr(direction.scale(along)) <= 0.8 * 0.8;
			})
			.min((first, second) -> Double.compare(first.position().distanceToSqr(start),
					second.position().distanceToSqr(start))).orElse(null);
		Vec3 beamEnd = target == null ? end : target.getBoundingBox().getCenter();
		TechniqueVfx.graniteBlast(player.level(), start, beamEnd);
		if (target == null) return;
		target.hurtServer(player.level(), player.damageSources().playerAttack(player), damage);
		if (target.isAlive() && damage == 3.0f) target.setDeltaMovement(target.getDeltaMovement().scale(1.2));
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
