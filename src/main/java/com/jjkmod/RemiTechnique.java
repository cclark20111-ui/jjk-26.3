package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;

import java.util.List;

public final class RemiTechnique {
	private static final double ATTACK_RANGE = 5.0;
	private static final double SWEEP_RADIUS = 5.0;
	private static final int HAIR_SCORPION_COOLDOWN_TICKS = 1000;
	private static final int HAIR_SWEEP_COOLDOWN_TICKS = 180;
	private static final ThreadLocal<LivingEntity> APPLYING_REDUCED_POISON_DAMAGE = new ThreadLocal<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("remi"), Component.literal("Remi"),
			Component.literal("A close-range fighter with poisonous hair attacks and powerful sweeping strikes."),
			Component.literal("40 CE. Poison Nature reduces poison damage by 65%. Hair Scorpion stabs a target within 5 blocks for 4.5 damage and Poison I for 8 seconds (30 CE, 50-second cooldown). Hair Sweep hits nearby entities for 4 damage, Poison I for 3 seconds, and strong knockback (15 CE, 9-second cooldown)."),
			40,
			List.of(
					new Ability(JJK.id("hair_scorpion"), Component.literal("Hair Scorpion"),
							Component.literal("Eject a hair scorpion tail up to 5 blocks toward the entity you are looking at. It deals 4.5 damage and Poison I for 8 seconds. Costs 30 CE; 50 second cooldown."),
							Items.SPIDER_EYE, 30, HAIR_SCORPION_COOLDOWN_TICKS,
							player -> findTarget(player) != null,
							Component.literal("Look directly at a target within 5 blocks."),
							RemiTechnique::hairScorpion, TechniqueVfx::hairScorpionActivation, null),
					new Ability(JJK.id("hair_sweep"), Component.literal("Hair Sweep"),
							Component.literal("Sweep hair through a 5-block radius, dealing 4 damage and Poison I for 3 seconds to nearby entities while knocking them back. Costs 15 CE; 9 second cooldown."),
							Items.SHEARS, 15, HAIR_SWEEP_COOLDOWN_TICKS, player -> true, Component.empty(),
							RemiTechnique::hairSweep, TechniqueVfx::hairSweepActivation, null)),
			RemiTechnique::applyPassive);

	private RemiTechnique() { }

	private static void applyPassive(ServerPlayer player) {
	}

	private static void hairScorpion(ServerPlayer player) {
		LivingEntity target = findTarget(player);
		if (target == null) return;
		Vec3 direction = target.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
		Vec3 start = player.getEyePosition().add(direction.scale(0.65));
		ServerLevel level = (ServerLevel) player.level();
		if (target.hurtServer(level, player.damageSources().playerAttack(player), 4.5f)) {
			target.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 0, true, true, true));
		}
	}

	private static LivingEntity findTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(ATTACK_RANGE),
				entity -> entity != player && entity.isAlive()
						&& entity.position().subtract(eye).lengthSqr() <= ATTACK_RANGE * ATTACK_RANGE
						&& entity.position().subtract(eye).normalize().dot(look) > 0.96
						&& player.hasLineOfSight(entity))
				.stream().min((first, second) -> Double.compare(
						first.position().distanceToSqr(eye), second.position().distanceToSqr(eye))).orElse(null);
	}

	private static void hairSweep(ServerPlayer player) {
		ServerLevel level = (ServerLevel) player.level();
		Vec3 center = player.position();
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
				player.getBoundingBox().inflate(SWEEP_RADIUS),
				entity -> entity != player && entity.isAlive()
						&& entity.distanceToSqr(center) <= SWEEP_RADIUS * SWEEP_RADIUS);
		for (LivingEntity target : targets) {
			if (target.hurtServer(level, player.damageSources().playerAttack(player), 4.0f)) {
				target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0, true, true, true));
			}
			Vec3 knockback = target.position().subtract(center).multiply(1.0, 0.0, 1.0).normalize();
			if (knockback.lengthSqr() > 0.0) {
				Vec3 velocity = target.getDeltaMovement();
				target.setDeltaMovement(velocity.x + knockback.x * 1.5, Math.max(0.35, velocity.y),
						velocity.z + knockback.z * 1.5);
			}
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (!(victim instanceof ServerPlayer player) || amount <= 0.0f
				|| APPLYING_REDUCED_POISON_DAMAGE.get() == victim
				|| !isRemi(player) || !player.hasEffect(MobEffects.POISON)
				|| !source.is(DamageTypes.MAGIC)) return true;

		LivingEntity previousVictim = APPLYING_REDUCED_POISON_DAMAGE.get();
		APPLYING_REDUCED_POISON_DAMAGE.set(victim);
		try {
			victim.hurtServer((ServerLevel) victim.level(), source, amount * 0.35f);
		} finally {
			if (previousVictim == null) APPLYING_REDUCED_POISON_DAMAGE.remove();
			else APPLYING_REDUCED_POISON_DAMAGE.set(previousVictim);
		}
		return false;
	}

	private static boolean isRemi(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}
}
