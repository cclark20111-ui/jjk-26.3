package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class HajimeKashimoTechnique {
	private static final int ABSORPTION_COST = 20;
	private static final int ABSORPTION_COOLDOWN_TICKS = 300;
	private static final int ABSORPTION_RELEASE_THRESHOLD = 20;
	private static final int SPEED_BOOST_DURATION_TICKS = 100;
	private static final UUID ELECTRICAL_SPEED_ID = UUID.fromString("6d8820c6-11f4-4c87-9379-cab373ac9674");
	private static final net.minecraft.resources.Identifier ELECTRICAL_SPEED_MODIFIER_ID =
			JJK.id("kashimo_electrical_speed");
	private static final ThreadLocal<LivingEntity> APPLYING_ELECTRICAL_DAMAGE = new ThreadLocal<>();
	private static final Map<UUID, Integer> HIT_COUNTS = new HashMap<>();
	private static final Map<UUID, Boolean> ABSORPTION_ARMED = new HashMap<>();
	private static final Map<UUID, Integer> ABSORBED_ENERGY = new HashMap<>();
	private static final Map<UUID, Boolean> STATIC_COUNTER_ARMED = new HashMap<>();
	private static final Map<UUID, SpeedBoost> SPEED_BOOSTS = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("hajime_kashimo"), Component.literal("Hajime Kashimo"),
			Component.literal("An electrifying fighter who absorbs and discharges cursed energy."),
			Component.literal("70 CE. Electrical Discharge shocks and ignites an entity for 1 extra damage on every fifth successful direct melee hit. Thermal-Electrical Transfer prevents fire damage in the Overworld except lava. Electrical Absorption costs 20 CE to arm; your next successful melee hit steals 5, 10, 15, or 20 CE from a player target. Reactivate with at least 20 stored CE to shock a looked-at target for 8 damage and set it on fire. Failed release attempts have a 15-second cooldown and preserve stored energy. Energy above 20 grants 1% movement speed per excess CE for 5 seconds. Static Counter costs 10 CE and arms a 5-damage fiery counter against the next entity that damages you, with 5% knockback."),
			70,
			List.of(
					new Ability(JJK.id("electrical_absorption"), Component.literal("Electrical Absorption"),
							Component.literal("Arm to steal 5, 10, 15, or 20 CE on your next successful melee hit. With at least 20 stored CE, reactivate while looking at a target to shock it for 8 damage and ignite it. Excess energy grants 1% movement speed per CE for 5 seconds. Costs 20 CE; insufficient charge triggers a 15-second cooldown without losing stored energy."),
							Items.COPPER_INGOT, ABSORPTION_COST, 0,
							player -> canAbsorbOrRelease(player),
							Component.literal("Look at a target to release 20 or more stored CE."),
							HajimeKashimoTechnique::activateAbsorption, TechniqueVfx::kashimoElectricity, null),
					new Ability(JJK.id("static_counter"), Component.literal("Static Counter"),
							Component.literal("Your next attacker takes 5 damage, catches fire, and is knocked back. Costs 10 CE; no cooldown."),
							Items.COPPER_INGOT, 10, 0, player -> true, Component.empty(),
							HajimeKashimoTechnique::armStaticCounter, TechniqueVfx::kashimoElectricity, null)),
			HajimeKashimoTechnique::tickPassive);

	private HajimeKashimoTechnique() { }

	private static boolean canAbsorbOrRelease(ServerPlayer player) {
		if (!ABSORPTION_ARMED.getOrDefault(player.getUUID(), false)) return true;
		if (ABSORBED_ENERGY.getOrDefault(player.getUUID(), 0) < ABSORPTION_RELEASE_THRESHOLD) return true;
		return findLookedAtTarget(player) != null;
	}

	private static void activateAbsorption(ServerPlayer player) {
		UUID id = player.getUUID();
		if (ABSORPTION_ARMED.getOrDefault(id, false)) {
			int stored = ABSORBED_ENERGY.getOrDefault(id, 0);
			if (stored < ABSORPTION_RELEASE_THRESHOLD) {
				ABSORPTION_ARMED.remove(id);
				JJK.setCustomCooldown(player, JJK.id("electrical_absorption"), 0, ABSORPTION_COOLDOWN_TICKS);
				player.sendSystemMessage(Component.literal("Not enough absorbed CE. Your stored energy is preserved; try again in 15 seconds."), true);
				return;
			}

			LivingEntity target = findLookedAtTarget(player);
			if (target == null) return;
			ABSORPTION_ARMED.remove(id);
			ABSORBED_ENERGY.remove(id);
			target.hurtServer((ServerLevel) target.level(), player.damageSources().magic(), 8.0f);
			target.setRemainingFireTicks(80);
			int excess = stored - ABSORPTION_RELEASE_THRESHOLD;
			if (excess > 0) applySpeedBoost(player, excess);
			player.sendSystemMessage(Component.literal("Electrical Absorption released! " + stored + " CE discharged."), true);
			return;
		}

		ABSORPTION_ARMED.put(id, true);
		player.sendSystemMessage(Component.literal("Electrical Absorption armed. Land a melee hit to steal CE."), true);
	}

	private static void armStaticCounter(ServerPlayer player) {
		STATIC_COUNTER_ARMED.put(player.getUUID(), true);
		player.sendSystemMessage(Component.literal("Static Counter armed against your next attacker."), true);
	}

	private static LivingEntity findLookedAtTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(32.0));
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32.0),
				entity -> entity != player && entity.isAlive()
						&& entity.getBoundingBox().inflate(0.2).clip(eye, end).isPresent())
				.stream().min((first, second) -> Double.compare(
						first.getBoundingBox().getCenter().distanceToSqr(eye),
						second.getBoundingBox().getCenter().distanceToSqr(eye))).orElse(null);
	}

	private static void applySpeedBoost(ServerPlayer player, int excessEnergy) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) return;
		speed.removeModifier(ELECTRICAL_SPEED_MODIFIER_ID);
		double multiplier = excessEnergy / 100.0;
		speed.addTransientModifier(new AttributeModifier(ELECTRICAL_SPEED_MODIFIER_ID,
				multiplier, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		SPEED_BOOSTS.put(player.getUUID(), new SpeedBoost(
				player.level().getServer().getTickCount() + SPEED_BOOST_DURATION_TICKS));
		player.sendSystemMessage(Component.literal("Electrical charge grants +" + (int) (multiplier * 100)
				+ "% movement speed for 5 seconds."), true);
	}

	private static void tickPassive(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		SpeedBoost boost = SPEED_BOOSTS.get(player.getUUID());
		if (boost != null && tick >= boost.expiresAt()) {
			AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
			if (speed != null) speed.removeModifier(ELECTRICAL_SPEED_MODIFIER_ID);
			SPEED_BOOSTS.remove(player.getUUID());
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (victim instanceof ServerPlayer player && amount > 0.0f && isKashimo(player)
				&& player.level().dimension() == Level.OVERWORLD
				&& source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.LAVA)) {
			return false;
		}

		if (amount > 0.0f && APPLYING_ELECTRICAL_DAMAGE.get() != victim
				&& source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& isKashimo(attacker) && victim != attacker) {
			UUID attackerId = attacker.getUUID();
			if (HIT_COUNTS.getOrDefault(attackerId, 0) >= 4) {
				APPLYING_ELECTRICAL_DAMAGE.set(victim);
				boolean successful;
				try {
					successful = victim.hurtServer((ServerLevel) victim.level(), source, amount + 1.0f);
				} finally {
					APPLYING_ELECTRICAL_DAMAGE.remove();
				}
				if (successful) {
					HIT_COUNTS.put(attackerId, 0);
					if (ABSORPTION_ARMED.getOrDefault(attackerId, false)) processAbsorptionHit(attacker, victim);
					victim.setRemainingFireTicks(80);
					TechniqueVfx.kashimoShock((ServerLevel) victim.level(), victim.position());
				}
				return false;
			}
		}
		return true;
	}

	static void afterDamage(LivingEntity victim, DamageSource source,
			float baseDamage, float damageTaken, boolean blocked) {
		if (damageTaken <= 0.0f || blocked || APPLYING_ELECTRICAL_DAMAGE.get() == victim) return;

		if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& isKashimo(attacker) && victim != attacker) {
			HIT_COUNTS.merge(attacker.getUUID(), 1, Integer::sum);
			if (ABSORPTION_ARMED.getOrDefault(attacker.getUUID(), false)) processAbsorptionHit(attacker, victim);
		}

		if (victim instanceof ServerPlayer player && isKashimo(player)
				&& source.getEntity() instanceof LivingEntity attacker && attacker != player
				&& STATIC_COUNTER_ARMED.remove(player.getUUID()) != null) {
			APPLYING_ELECTRICAL_DAMAGE.set(attacker);
			try {
				attacker.hurtServer((ServerLevel) attacker.level(), player.damageSources().playerAttack(player), 5.0f);
			} finally {
				APPLYING_ELECTRICAL_DAMAGE.remove();
			}
			attacker.setRemainingFireTicks(80);
			Vec3 away = attacker.position().subtract(player.position()).multiply(1.0, 0.0, 1.0).normalize();
			attacker.setDeltaMovement(attacker.getDeltaMovement().add(away.scale(0.05)));
			if (attacker instanceof ServerPlayer targetPlayer) {
				targetPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(targetPlayer));
			}
			TechniqueVfx.kashimoShock((ServerLevel) attacker.level(), attacker.position());
		}
	}

	static void afterDeath(LivingEntity victim, DamageSource source) {
		if (APPLYING_ELECTRICAL_DAMAGE.get() == victim
				|| !(source.getEntity() instanceof ServerPlayer attacker) || source.getDirectEntity() != attacker
				|| !isKashimo(attacker) || victim == attacker
				) return;
		HIT_COUNTS.merge(attacker.getUUID(), 1, Integer::sum);
		if (ABSORPTION_ARMED.getOrDefault(attacker.getUUID(), false)) processAbsorptionHit(attacker, victim);
	}

	private static void processAbsorptionHit(ServerPlayer attacker, LivingEntity victim) {
		if (ABSORPTION_ARMED.remove(attacker.getUUID()) != null) stealEnergy(attacker, victim);
	}

	private static void stealEnergy(ServerPlayer attacker, LivingEntity victim) {
		ABSORPTION_ARMED.remove(attacker.getUUID());
		if (!(victim instanceof ServerPlayer target) || !isPlayerEnergyAvailable(target)) {
			attacker.sendSystemMessage(Component.literal("This target has no cursed energy to steal."), true);
			return;
		}

		int[] options = {5, 10, 15, 20};
		int requested = options[attacker.getRandom().nextInt(options.length)];
		int stolen = Math.min(requested, target.getAttachedOrCreate(JJK.CURSED_ENERGY));
		int maximum = TechniqueRegistry.find(net.minecraft.resources.Identifier.tryParse(
				target.getAttachedOrCreate(JJK.TECHNIQUE))).map(Technique::maxCursedEnergy).orElse(0);
		JJK.setCursedEnergy(target, target.getAttachedOrCreate(JJK.CURSED_ENERGY) - stolen, maximum);
		int total = ABSORBED_ENERGY.merge(attacker.getUUID(), stolen, Integer::sum);
		attacker.sendSystemMessage(Component.literal("Stole " + stolen + " CE. Electrical charge: " + total + "."), true);
		if (target != attacker) {
			target.sendSystemMessage(Component.literal("Kashimo stole " + stolen + " of your CE."), true);
		}
	}

	private static boolean isPlayerEnergyAvailable(ServerPlayer player) {
		return player.getAttachedOrCreate(JJK.CURSED_ENERGY) > 0
				&& !player.getAttachedOrCreate(JJK.TECHNIQUE).isEmpty();
	}

	static void clear(ServerPlayer player) {
		UUID id = player.getUUID();
		HIT_COUNTS.remove(id);
		ABSORPTION_ARMED.remove(id);
		ABSORBED_ENERGY.remove(id);
		STATIC_COUNTER_ARMED.remove(id);
		SPEED_BOOSTS.remove(id);
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) speed.removeModifier(ELECTRICAL_SPEED_MODIFIER_ID);
	}

	private static boolean isKashimo(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	private record SpeedBoost(long expiresAt) { }
}
