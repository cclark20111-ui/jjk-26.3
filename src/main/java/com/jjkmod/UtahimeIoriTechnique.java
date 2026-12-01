package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class UtahimeIoriTechnique {
	private static final int RITUAL_CHARGE_TICKS = 100;
	private static final int AMPLIFICATION_CHARGE_TICKS = 40;
	private static final int RITUAL_COOLDOWN_TICKS = 1100;
	private static final int AMPLIFICATION_COOLDOWN_TICKS = 300;
	private static final int RITUAL_DURATION_TICKS = 300;
	private static final int AMPLIFIED_RITUAL_DURATION_TICKS = 600;
	private static final int RITUAL_INTERRUPT_COST = 15;
	private static final int AMPLIFICATION_INTERRUPT_COST = 15;
	private static final double TEAM_RADIUS = 5.0;
	private static final double RITUAL_RADIUS = 10.0;
	private static final double AMPLIFIED_RITUAL_RADIUS = 15.0;
	private static final Map<UUID, Charge> CHARGES = new HashMap<>();
	private static final Map<UUID, Ritual> RITUALS = new HashMap<>();
	private static final Map<UUID, Stillness> STILLNESS = new HashMap<>();
	private static final Map<UUID, Double> FRACTIONAL_REGEN = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("utahime_iori"), Component.literal("Utahime Iori"),
			Component.literal("A support technique that strengthens cursed energy regeneration through ritual."),
			Component.literal("100 CE. Healing Presence increases allied players' CE regeneration by 5% within 5 blocks. Serene Concentration increases your CE regeneration by 25% after standing still for 10 seconds. Forbidden Ritual Area charges for 5 seconds while stationary, then boosts regeneration by 30% in a 10-block radius for 15 seconds (60 CE, 55-second cooldown). Ritual Amplification charges for 2 seconds while stationary, then upgrades your active ritual to a 15-block radius, 50% regeneration bonus, Regeneration I, and 30 seconds remaining (30 CE, 15-second cooldown). Interrupted charges consume 25% or 50% of their CE cost."),
			100,
			List.of(
					new Ability(JJK.id("forbidden_ritual_area"), Component.literal("Forbidden Ritual Area"),
							Component.literal("Stand still for 5 seconds to create a ritual circle. Players inside regenerate CE 30% faster for 15 seconds. Costs 60 CE; 55 second cooldown. Moving or taking damage interrupts the charge and consumes 15 CE."),
							Items.AMETHYST_SHARD, 60, RITUAL_COOLDOWN_TICKS,
							player -> !CHARGES.containsKey(player.getUUID())
									&& !RITUALS.containsKey(player.getUUID()),
							Component.literal("You already have a ritual or ritual charge in progress."),
							UtahimeIoriTechnique::startRitualCharge, UtahimeIoriTechnique::ritualChargeEffect, null),
					new Ability(JJK.id("ritual_amplification"), Component.literal("Ritual Amplification"),
							Component.literal("Stand still for 2 seconds while your ritual is active to amplify it: radius 15, CE regeneration +50%, Regeneration I, and 30 seconds remaining. Costs 30 CE; 15 second cooldown. Moving or taking damage interrupts the charge and consumes 15 CE."),
							Items.GLOWSTONE_DUST, 30, AMPLIFICATION_COOLDOWN_TICKS,
							player -> RITUALS.containsKey(player.getUUID())
									&& !RITUALS.get(player.getUUID()).amplified()
									&& !CHARGES.containsKey(player.getUUID()),
							Component.literal("You need an active, unamplified Forbidden Ritual Area."),
							UtahimeIoriTechnique::startAmplificationCharge,
							UtahimeIoriTechnique::amplificationChargeEffect, null)),
			UtahimeIoriTechnique::applyPassive);

	private UtahimeIoriTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		Stillness stillness = STILLNESS.get(player.getUUID());
		if (stillness == null || stillness.position().distanceToSqr(player.position()) > 0.0001) {
			STILLNESS.put(player.getUUID(), new Stillness(player.position(), tick));
		}
		tickCharge(player, tick);
	}

	private static void startRitualCharge(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		CHARGES.put(player.getUUID(), new Charge(ChargeType.RITUAL, tick, player.position()));
		player.sendSystemMessage(Component.literal("Forbidden Ritual Area charging. Stand still for 5 seconds."), true);
	}

	private static void startAmplificationCharge(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		CHARGES.put(player.getUUID(), new Charge(ChargeType.AMPLIFICATION, tick, player.position()));
		player.sendSystemMessage(Component.literal("Ritual Amplification charging. Stand still for 2 seconds."), true);
	}

	private static void tickCharge(ServerPlayer player, long tick) {
		Charge charge = CHARGES.get(player.getUUID());
		if (charge == null) return;
		if (!player.isAlive() || !isUtahime(player) || JJK.isTechniqueDisabled(player)
				|| charge.position().distanceToSqr(player.position()) > 0.0001) {
			cancelCharge(player, charge);
			return;
		}

		int duration = charge.type() == ChargeType.RITUAL ? RITUAL_CHARGE_TICKS : AMPLIFICATION_CHARGE_TICKS;
		if (tick - charge.startedAt() >= duration) {
			CHARGES.remove(player.getUUID());
			if (charge.type() == ChargeType.RITUAL) {
				RITUALS.put(player.getUUID(), new Ritual(player.level(), player.position(), tick, false));
				player.sendSystemMessage(Component.literal("Forbidden Ritual Area established for 15 seconds."), true);
				TechniqueVfx.forbiddenRitualArea((ServerLevel) player.level(), player.position(), RITUAL_RADIUS, false);
			} else {
				Ritual ritual = RITUALS.get(player.getUUID());
				if (ritual != null && ritual.level() == player.level()) {
					RITUALS.put(player.getUUID(), new Ritual(ritual.level(), ritual.center(), tick,
							true, tick + AMPLIFIED_RITUAL_DURATION_TICKS));
					player.sendSystemMessage(Component.literal("Ritual Amplification! The area is empowered for 30 seconds."), true);
					TechniqueVfx.forbiddenRitualArea((ServerLevel) player.level(), ritual.center(),
							AMPLIFIED_RITUAL_RADIUS, true);
				}
			}
		} else if (tick % 20L == 0L) {
			if (charge.type() == ChargeType.RITUAL) ritualChargeEffect(player);
			else amplificationChargeEffect(player);
		}
	}

	private static void cancelCharge(ServerPlayer player, Charge charge) {
		if (!CHARGES.remove(player.getUUID(), charge)) return;
		int penalty = charge.type() == ChargeType.RITUAL
				? RITUAL_INTERRUPT_COST : AMPLIFICATION_INTERRUPT_COST;
		JJK.setCursedEnergy(player, player.getAttachedOrCreate(JJK.CURSED_ENERGY) + penalty,
				TECHNIQUE.maxCursedEnergy());
		player.sendSystemMessage(Component.literal("Ritual charge interrupted. " + penalty + " CE was consumed."), true);
	}

	private static void ritualChargeEffect(ServerPlayer player) {
		TechniqueVfx.ritualCharge(player, false);
	}

	private static void amplificationChargeEffect(ServerPlayer player) {
		TechniqueVfx.ritualCharge(player, true);
	}

	static void afterDamage(net.minecraft.world.entity.LivingEntity victim,
			net.minecraft.world.damagesource.DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (victim instanceof ServerPlayer player && damageTaken > 0.0f) {
			Charge charge = CHARGES.get(player.getUUID());
			if (charge != null) cancelCharge(player, charge);
		}
	}

	static void tickServer(MinecraftServer server, long tick) {
		RITUALS.entrySet().removeIf(entry -> {
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			Ritual ritual = entry.getValue();
			boolean expired = tick >= ritual.expiresAt();
			if (owner == null || !owner.isAlive() || owner.level() != ritual.level()
					|| !isUtahime(owner) || JJK.isTechniqueDisabled(owner) || expired) {
				if (owner != null && expired) owner.sendSystemMessage(Component.literal("Forbidden Ritual Area ended."), true);
				return true;
			}
			if (tick % 10L == 0L) {
				TechniqueVfx.forbiddenRitualArea(ritual.level(), ritual.center(),
						ritual.amplified() ? AMPLIFIED_RITUAL_RADIUS : RITUAL_RADIUS, ritual.amplified());
			}
			if (ritual.amplified() && tick % 20L == 0L) {
				for (ServerPlayer player : ritual.level().players()) {
					if (player.position().distanceToSqr(ritual.center())
							<= AMPLIFIED_RITUAL_RADIUS * AMPLIFIED_RITUAL_RADIUS) {
						player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 0, true, false, false));
					}
				}
			}
			return false;
		});

	}

	static double regenerationBonus(ServerPlayer player) {
		double bonus = 0.0;
		if (isUtahime(player) && !JJK.isTechniqueDisabled(player)) {
			Stillness stillness = STILLNESS.get(player.getUUID());
			long tick = player.level().getServer().getTickCount();
			if (stillness != null && stillness.position().distanceToSqr(player.position()) <= 0.0001
					&& tick - stillness.startedAt() >= 200L) bonus += 0.25;
		}

		for (ServerPlayer owner : player.level().players()) {
			if (!isUtahime(owner) || JJK.isTechniqueDisabled(owner)) continue;
			if (owner.getTeam() != null && owner.getTeam().equals(player.getTeam())
					&& owner.distanceToSqr(player) <= TEAM_RADIUS * TEAM_RADIUS) bonus += 0.05;
		}

		for (Ritual ritual : RITUALS.values()) {
			if (ritual.level() == player.level()) {
				double radius = ritual.amplified() ? AMPLIFIED_RITUAL_RADIUS : RITUAL_RADIUS;
				if (player.position().distanceToSqr(ritual.center()) <= radius * radius) {
					bonus += ritual.amplified() ? 0.50 : 0.30;
				}
			}
		}
		return bonus;
	}

	static void clear(ServerPlayer player) {
		UUID playerId = player.getUUID();
		Charge charge = CHARGES.remove(playerId);
		if (charge != null && player.isAlive()) {
			int penalty = charge.type() == ChargeType.RITUAL
					? RITUAL_INTERRUPT_COST : AMPLIFICATION_INTERRUPT_COST;
			JJK.setCursedEnergy(player, player.getAttachedOrCreate(JJK.CURSED_ENERGY) + penalty,
					TECHNIQUE.maxCursedEnergy());
		}
		RITUALS.remove(playerId);
		STILLNESS.remove(playerId);
		FRACTIONAL_REGEN.remove(playerId);
	}

	static void disconnect(ServerPlayer player) {
		UUID playerId = player.getUUID();
		Charge charge = CHARGES.remove(playerId);
		if (charge != null) {
			int penalty = charge.type() == ChargeType.RITUAL
					? RITUAL_INTERRUPT_COST : AMPLIFICATION_INTERRUPT_COST;
			player.setAttached(JJK.CURSED_ENERGY,
					Math.min(TECHNIQUE.maxCursedEnergy(),
							player.getAttachedOrCreate(JJK.CURSED_ENERGY) + penalty));
		}
		RITUALS.remove(playerId);
		STILLNESS.remove(playerId);
		FRACTIONAL_REGEN.remove(playerId);
	}

	static int extraRegeneration(ServerPlayer player) {
		UUID id = player.getUUID();
		double accumulated = FRACTIONAL_REGEN.getOrDefault(id, 0.0) + regenerationBonus(player);
		int extra = (int) accumulated;
		FRACTIONAL_REGEN.put(id, accumulated - extra);
		return extra;
	}

	private static boolean isUtahime(Player player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private enum ChargeType { RITUAL, AMPLIFICATION }
	private record Charge(ChargeType type, long startedAt, Vec3 position) { }
	private record Stillness(Vec3 position, long startedAt) { }

	private record Ritual(ServerLevel level, Vec3 center, long startedAt, boolean amplified, long expiresAt) {
		private Ritual(ServerLevel level, Vec3 center, long startedAt, boolean amplified) {
			this(level, center, startedAt, amplified, startedAt + RITUAL_DURATION_TICKS);
		}
	}
}
