package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RantaZeninTechnique {
	private static final Map<UUID, GazeState> PARALYZING_GAZES = new HashMap<>();
	private static final Map<UUID, GlareState> CONSUMING_GLARES = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("ranta_zenin"), Component.literal("Ranta Zenin"),
			Component.literal("A gaze-based technique that restrains and drains opponents."),
			Component.literal("40 CE. Passive: 20/20 Vision grants permanent Night Vision."), 40,
			List.of(
					new Ability(JJK.id("paralyzing_gaze"), Component.literal("Paralyzing Gaze"),
							Component.literal("Hold your gaze on an opponent to immobilize them for up to 10 seconds. Moving cancels the gaze. Releasing applies Weakness II to the target for 3 seconds and Darkness and Blindness to you for 5 seconds, with stronger eye strain every 2 seconds. Costs 20 CE; 20 second cooldown."),
							Items.ENDER_EYE, 20, 400, player -> findTarget(player) != null,
							Component.literal("Look directly at an opponent to use Paralyzing Gaze."),
							RantaZeninTechnique::startParalyzingGaze, TechniqueVfx::rantaGaze,
							RantaZeninTechnique::releaseParalyzingGaze),
					new Ability(JJK.id("consuming_glare"), Component.literal("Consuming Glare"),
							Component.literal("Slows your target with Slowness IV for 4 seconds and gives you Darkness for 3 seconds. While active for up to 10 seconds, drains 2 CE per second from a player target. Taking damage cancels it. Costs 10 CE; 12 second cooldown."),
							Items.SPIDER_EYE, 10, 240, player -> findTarget(player) instanceof ServerPlayer,
							Component.literal("Look directly at an opposing player to use Consuming Glare."),
							RantaZeninTechnique::startConsumingGlare, TechniqueVfx::rantaGaze, null)),
			RantaZeninTechnique::applyPassive);

	private RantaZeninTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 220, 0, true, false, false));
		tickParalyzingGaze(player);
		tickConsumingGlare(player);
	}

	private static LivingEntity findTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12.0),
				entity -> entity != player && entity.isAlive() && entity.position().subtract(eye).lengthSqr() <= 144.0
						&& entity.position().subtract(eye).normalize().dot(look) > 0.985
						&& player.hasLineOfSight(entity)).stream()
				.min((first, second) -> Double.compare(look.dot(first.position().subtract(eye)),
						look.dot(second.position().subtract(eye)))).orElse(null);
	}

	private static void startParalyzingGaze(ServerPlayer player) {
		LivingEntity target = findTarget(player);
		if (target != null) PARALYZING_GAZES.put(player.getUUID(), new GazeState(target,
				player.level().getServer().getTickCount(), player.position()));
	}

	private static void releaseParalyzingGaze(ServerPlayer player) {
		GazeState state = PARALYZING_GAZES.remove(player.getUUID());
		if (state == null) return;
		finishGaze(player, state);
	}

	private static void tickParalyzingGaze(ServerPlayer player) {
		GazeState state = PARALYZING_GAZES.get(player.getUUID());
		if (state == null) return;
		long now = player.level().getServer().getTickCount();
		long elapsed = now - state.startedAt;
		if (player.position().distanceToSqr(state.startPosition) > 0.0001 || findTarget(player) != state.target || !state.target.isAlive()
				|| state.target.level() != player.level() || elapsed >= 200L) {
			PARALYZING_GAZES.remove(player.getUUID());
			finishGaze(player, state);
			return;
		}
		state.target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 3, 255, true, false, false));
	}

	private static void finishGaze(ServerPlayer player, GazeState state) {
		long elapsed = Math.min(200L, player.level().getServer().getTickCount() - state.startedAt);
		int strain = (int) (elapsed / 40L);
		if (state.target.isAlive() && state.target.level() == player.level()) {
			state.target.removeEffect(MobEffects.SLOWNESS);
			state.target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, true, false, false));
		}
		if (strain > 0) {
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, strain - 1, true, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, strain - 1, true, false, false));
		}
	}

	private static void startConsumingGlare(ServerPlayer player) {
		if (!(findTarget(player) instanceof ServerPlayer target)) return;
		long now = player.level().getServer().getTickCount();
		CONSUMING_GLARES.put(player.getUUID(), new GlareState(target, now, now));
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 3, true, false, false));
		player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, true, false, false));
	}

	static void clear(ServerPlayer player) {
		GazeState gaze = PARALYZING_GAZES.remove(player.getUUID());
		if (gaze != null && gaze.target.isAlive()) gaze.target.removeEffect(MobEffects.SLOWNESS);
		CONSUMING_GLARES.remove(player.getUUID());
	}

	private static void tickConsumingGlare(ServerPlayer player) {
		GlareState state = CONSUMING_GLARES.get(player.getUUID());
		if (state == null) return;
		long now = player.level().getServer().getTickCount();
		if (!state.target.isAlive() || state.target.level() != player.level() || now - state.startedAt >= 200L) {
			CONSUMING_GLARES.remove(player.getUUID());
			return;
		}
		if (now - state.lastDrainAt >= 20L) {
			int maximum = TechniqueRegistry.find(net.minecraft.resources.Identifier.tryParse(
					state.target.getAttachedOrCreate(JJK.TECHNIQUE))).map(Technique::maxCursedEnergy).orElse(0);
			JJK.setCursedEnergy(state.target, state.target.getAttachedOrCreate(JJK.CURSED_ENERGY) - 2, maximum);
			state.lastDrainAt = now;
		}
	}

	static void afterDamage(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source,
			float baseDamage, float damageTaken, boolean blocked) {
		if (victim instanceof ServerPlayer player && damageTaken > 0 && CONSUMING_GLARES.remove(player.getUUID()) != null) {
			player.sendSystemMessage(Component.literal("Consuming Glare ended because you took damage."), true);
		}
	}

	private static final class GazeState {
		private final LivingEntity target;
		private final long startedAt;
		private final Vec3 startPosition;
		private GazeState(LivingEntity target, long startedAt, Vec3 startPosition) {
			this.target = target;
			this.startedAt = startedAt;
			this.startPosition = startPosition;
		}
	}

	private static final class GlareState {
		private final ServerPlayer target;
		private final long startedAt;
		private long lastDrainAt;
		private GlareState(ServerPlayer target, long startedAt, long lastDrainAt) {
			this.target = target;
			this.startedAt = startedAt;
			this.lastDrainAt = lastDrainAt;
		}
	}
}
