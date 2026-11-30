package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class IoriHazenokiTechnique {
	private static final double BODILY_RADIUS = 5.0;
	private static final double SUICIDE_RADIUS = 7.0;
	private static final Map<UUID, SuicideCharge> SUICIDE_CHARGES = new HashMap<>();
	private static final Map<UUID, DamageCapture> BLAST_DAMAGE = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("iori_hazenoki"), Component.literal("Iori Hazenoki"),
			Component.literal("An explosive technique with blast resistance and powerful area attacks."),
			Component.literal("60 CE. Passives: 85% resistance to explosive damage and 10% increased knockback dealt."),
			60,
			List.of(
					new Ability(JJK.id("bodily_detonation"), Component.literal("Bodily Detonation"),
							Component.literal("Form and detonate an explosive snowball. Living entities within 5 blocks take 4 damage; you take 2.5 damage. Costs 10 CE; 4 second cooldown."),
							Items.SNOWBALL, 10, 80, player -> true, Component.empty(),
							IoriHazenokiTechnique::bodilyDetonation, TechniqueVfx::bodilyDetonation, null),
					new Ability(JJK.id("explosive_suicide"), Component.literal("Explosive Suicide"),
							Component.literal("Create a 7-block radius and apply Slowness III to those inside. After 5 seconds, explode for 15 damage to everyone in the area and yourself. Then gain Regeneration I and Absorption I. Costs 60 CE."),
							Items.TNT, 60, 0, player -> !SUICIDE_CHARGES.containsKey(player.getUUID()), Component.empty(),
							IoriHazenokiTechnique::startSuicideCharge, TechniqueVfx::explosiveCharge, null)),
			IoriHazenokiTechnique::applyPassive);

	private IoriHazenokiTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		tickSuicideCharge(player);
	}

	private static void bodilyDetonation(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		DamageSource explosion = level.damageSources().source(ModDamageTypes.IORI_EXPLOSION, player, player);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(BODILY_RADIUS),
				entity -> entity != player && entity.isAlive() && entity.distanceToSqr(center) <= BODILY_RADIUS * BODILY_RADIUS)) {
			target.hurtServer(level, explosion, 4.0f);
		}
		player.hurtServer(level, explosion, 2.5f);
	}

	private static void startSuicideCharge(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		long detonateAt = level.getServer().getTickCount() + 100L;
		SUICIDE_CHARGES.put(player.getUUID(), new SuicideCharge(level, center, detonateAt));
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				player.getBoundingBox().inflate(SUICIDE_RADIUS),
				entity -> entity.isAlive() && entity.distanceToSqr(center) <= SUICIDE_RADIUS * SUICIDE_RADIUS)) {
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2, true, false, false));
		}
		player.sendSystemMessage(Component.literal("Explosive Suicide charged. Detonation in 5 seconds."), true);
	}

	private static void tickSuicideCharge(ServerPlayer player) {
		SuicideCharge charge = SUICIDE_CHARGES.get(player.getUUID());
		if (charge == null) return;
		if (!player.isAlive() || player.level() != charge.level()
				|| !TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				|| JJK.isTechniqueDisabled(player)) {
			SUICIDE_CHARGES.remove(player.getUUID());
			return;
		}
		long tick = player.level().getServer().getTickCount();
		if (tick < charge.detonateAt()) {
			if ((charge.detonateAt() - tick) % 20L == 0L) TechniqueVfx.explosiveCharge(player);
			return;
		}
		SUICIDE_CHARGES.remove(player.getUUID());
		detonateSuicide(player, charge);
	}

	private static void detonateSuicide(ServerPlayer player, SuicideCharge charge) {
		ServerLevel level = charge.level();
		DamageSource explosion = level.damageSources().source(ModDamageTypes.IORI_EXPLOSION, player, player);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				new net.minecraft.world.phys.AABB(charge.center(), charge.center()).inflate(SUICIDE_RADIUS),
				entity -> entity != player && entity.isAlive()
						&& entity.distanceToSqr(charge.center()) <= SUICIDE_RADIUS * SUICIDE_RADIUS)) {
			target.hurtServer(level, explosion, 15.0f);
		}
		if (player.isAlive()) player.hurtServer(level, explosion, 15.0f);
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, true, false, false));
		player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 0, true, false, false));
		TechniqueVfx.explosiveDetonation(level, charge.center());
	}

	static boolean preventBlastDeath(LivingEntity victim, DamageSource source, float damage) {
		return !(victim instanceof ServerPlayer player && isIori(player) && !JJK.isTechniqueDisabled(player)
				&& source.is(DamageTypeTags.IS_EXPLOSION));
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (victim instanceof ServerPlayer player && isIori(player) && !JJK.isTechniqueDisabled(player)
				&& source.is(DamageTypeTags.IS_EXPLOSION)) {
			BLAST_DAMAGE.put(player.getUUID(), new DamageCapture(source, player.getHealth()));
		}
		return true;
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage,
			float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0) return;
		if (victim instanceof ServerPlayer player && isIori(player) && !JJK.isTechniqueDisabled(player)
				&& source.is(DamageTypeTags.IS_EXPLOSION)) {
			DamageCapture capture = BLAST_DAMAGE.remove(player.getUUID());
			float health = capture != null && capture.source() == source
					? capture.healthBefore() - damageTaken * 0.15f
					: player.getHealth() + damageTaken * 0.85f;
			player.setHealth(Math.max(0.0f, Math.min(player.getMaxHealth(), health)));
			if (health <= 0.0f) player.die(source);
		}
		if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim && isIori(attacker)
				&& !JJK.isTechniqueDisabled(attacker)) {
			Vec3 velocity = victim.getDeltaMovement();
			victim.setDeltaMovement(velocity.scale(1.1));
		}
	}

	static void clear(ServerPlayer player) {
		SUICIDE_CHARGES.remove(player.getUUID());
		BLAST_DAMAGE.remove(player.getUUID());
	}

	private static boolean isIori(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private record SuicideCharge(ServerLevel level, Vec3 center, long detonateAt) { }
	private record DamageCapture(DamageSource source, float healthBefore) { }
}
