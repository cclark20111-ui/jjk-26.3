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
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class NaoyaZeninTechnique {
	private static final int PROJECTION_DURATION_TICKS = 160;
	private static final int FRAME_FREEZE_DURATION_TICKS = 20;
	private static final Identifier NATURAL_SPEED_ID = JJK.id("naoya_natural_speed");
	private static final Identifier PROJECTION_SPEED_ID = JJK.id("naoya_projection_speed");
	private static final ThreadLocal<LivingEntity> APPLYING_BONUS = new ThreadLocal<>();
	private static final Map<UUID, Projection> PROJECTIONS = new HashMap<>();
	private static final Map<UUID, Long> FREEZE_ARMED = new HashMap<>();
	private static final Map<UUID, HitCombo> HIT_COMBOS = new HashMap<>();
	private static final Map<UUID, FrameFrozen> FRAME_FROZEN = new HashMap<>();
	private static final Map<UUID, Long> COLLISION_FROZEN = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("naoya_zenin"), Component.literal("Naoya Zenin"),
			Component.literal("Accelerate through Projection Sorcery and punish opponents caught in frozen frames."),
			Component.literal("80 CE. Natural Speed increases movement speed by 15%. Projection Failure freezes you for one second if you collide with a solid block while Projection Sorcery is active. Frame Shatter deals 3 bonus damage to an opponent you have frame-frozen and ends their freeze. Projection Sorcery costs 30 CE and accelerates for up to eight seconds, gaining 15% movement speed and 5% damage per second. Frame Freeze costs 20 CE; land four consecutive hits without being hit back to freeze that opponent for one second."),
			80,
			List.of(
					new Ability(JJK.id("projection_sorcery"), Component.literal("Projection Sorcery"),
							Component.literal("Accelerate for up to 8 seconds, gaining 15% speed and 5% damage each second. Colliding with a block freezes you for 1 second. Costs 30 CE."),
							Items.CLOCK, 30, 0, player -> !PROJECTIONS.containsKey(player.getUUID()), Component.empty(),
							NaoyaZeninTechnique::startProjection, TechniqueVfx::naoyaProjection, null),
					new Ability(JJK.id("frame_freeze"), Component.literal("Frame Freeze"),
							Component.literal("Arm Frame Freeze. Land four consecutive hits without being hit back to freeze your target for 1 second. Costs 20 CE."),
							Items.PACKED_ICE, 20, 0, player -> !FREEZE_ARMED.containsKey(player.getUUID()), Component.empty(),
							NaoyaZeninTechnique::armFrameFreeze, TechniqueVfx::naoyaFrameFreeze, null)),
			player -> tickPlayer(player, player.level().getServer().getTickCount()));

	private NaoyaZeninTechnique() { }

	private static void startProjection(ServerPlayer player) {
		long now = player.level().getServer().getTickCount();
		PROJECTIONS.put(player.getUUID(), new Projection(now, 0));
		player.sendSystemMessage(Component.literal("Projection Sorcery activated! Keep moving to build speed and damage."), true);
	}

	private static void armFrameFreeze(ServerPlayer player) {
		FREEZE_ARMED.put(player.getUUID(), Long.MAX_VALUE);
		HIT_COMBOS.remove(player.getUUID());
		player.sendSystemMessage(Component.literal("Frame Freeze armed. Land four consecutive unanswered hits."), true);
	}

	private static void tickPlayer(ServerPlayer player, long tick) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (isNaoya(player)) {
			if (speed != null && !speed.hasModifier(NATURAL_SPEED_ID)) {
				speed.addTransientModifier(new AttributeModifier(NATURAL_SPEED_ID, 0.15,
						AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
		} else if (speed != null) {
			speed.removeModifier(NATURAL_SPEED_ID);
		}

		Projection projection = PROJECTIONS.get(player.getUUID());
		if (projection != null) {
			if (!player.isAlive() || !isNaoya(player) || JJK.isTechniqueDisabled(player)
					|| tick >= projection.expiresAt()) {
				endProjection(player);
			} else if (player.horizontalCollision) {
				COLLISION_FROZEN.put(player.getUUID(), tick + FRAME_FREEZE_DURATION_TICKS);
				player.sendSystemMessage(Component.literal("Projection Failure! You crashed into a block."), true);
				endProjection(player);
			} else {
				int stage = Math.min(8, (int) ((tick - projection.startedAt()) / 20L) + 1);
				if (stage != projection.stage()) {
					PROJECTIONS.put(player.getUUID(), new Projection(projection.startedAt(), stage));
					if (speed != null) {
						speed.removeModifier(PROJECTION_SPEED_ID);
						speed.addTransientModifier(new AttributeModifier(PROJECTION_SPEED_ID, stage * 0.15,
								AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
					}
					player.sendSystemMessage(Component.literal("Projection Sorcery: frame " + stage
							+ " — speed +" + (stage * 15) + "%; damage +" + (stage * 5) + "%."), true);
				}
			}
		}

		Long frozenUntil = COLLISION_FROZEN.get(player.getUUID());
		if (frozenUntil != null) {
			if (tick >= frozenUntil) COLLISION_FROZEN.remove(player.getUUID());
			else {
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 2, 10, true, false, false));
				player.setDeltaMovement(Vec3.ZERO);
			}
		}
		Long armedUntil = FREEZE_ARMED.get(player.getUUID());
		if (armedUntil != null && (!isNaoya(player) || JJK.isTechniqueDisabled(player))) {
			FREEZE_ARMED.remove(player.getUUID());
			HIT_COMBOS.remove(player.getUUID());
		}
	}

	public static void tickServer(MinecraftServer server, long tick) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) tickPlayer(player, tick);
		Iterator<Map.Entry<UUID, FrameFrozen>> iterator = FRAME_FROZEN.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			FrameFrozen frozen = entry.getValue();
			if (!frozen.target().isAlive() || tick >= frozen.expiresAt()
					|| !isNaoya(frozen.owner()) || JJK.isTechniqueDisabled(frozen.owner())) {
				frozen.target().removeEffect(MobEffects.SLOWNESS);
				iterator.remove();
			} else {
				frozen.target().addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 2, 10, true, false, false));
				frozen.target().setDeltaMovement(Vec3.ZERO);
			}
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0.0f || APPLYING_BONUS.get() == victim
				|| !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isNaoya(attacker) || victim == attacker) return true;

		int stage = projectionStage(attacker);
		FrameFrozen frozen = FRAME_FROZEN.get(victim.getUUID());
		boolean shatter = frozen != null && frozen.owner() == attacker;
		if (stage == 0 && !shatter) return true;

		float adjustedDamage = amount * (1.0f + stage * 0.05f) + (shatter ? 3.0f : 0.0f);
		APPLYING_BONUS.set(victim);
		try {
			boolean successful = victim.hurtServer((ServerLevel) victim.level(), source, adjustedDamage);
			if (successful && shatter) {
				FRAME_FROZEN.remove(victim.getUUID());
				victim.removeEffect(MobEffects.SLOWNESS);
				attacker.sendSystemMessage(Component.literal("Frame Shatter! +3 damage."), true);
			}
		} finally {
			APPLYING_BONUS.remove();
		}
		return false;
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0.0f || APPLYING_BONUS.get() == victim) return;
		long tick = victim.level().getServer().getTickCount();

		if (victim instanceof ServerPlayer defender && FREEZE_ARMED.containsKey(defender.getUUID())
				&& source.getEntity() instanceof LivingEntity attacker && attacker != defender) {
			FREEZE_ARMED.remove(defender.getUUID());
			HIT_COMBOS.remove(defender.getUUID());
		}

		if (!(source.getEntity() instanceof ServerPlayer attacker) || source.getDirectEntity() != attacker
				|| victim == attacker || !isNaoya(attacker)) return;
		UUID attackerId = attacker.getUUID();
		FrameFrozen frozen = FRAME_FROZEN.get(victim.getUUID());
		if (frozen != null && frozen.owner() == attacker) {
			FRAME_FROZEN.remove(victim.getUUID());
			victim.removeEffect(MobEffects.SLOWNESS);
			return;
		}
		Long armedUntil = FREEZE_ARMED.get(attackerId);
		if (armedUntil == null || tick >= armedUntil) return;

		HitCombo combo = HIT_COMBOS.get(attackerId);
		int count = combo != null && combo.target() == victim
				? combo.hits() + 1 : 1;
		if (count >= 4) {
			HIT_COMBOS.remove(attackerId);
			FREEZE_ARMED.remove(attackerId);
			FRAME_FROZEN.put(victim.getUUID(), new FrameFrozen(attacker, victim, tick + FRAME_FREEZE_DURATION_TICKS));
			victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, FRAME_FREEZE_DURATION_TICKS, 10, true, false, false));
			victim.setDeltaMovement(Vec3.ZERO);
			TechniqueVfx.naoyaFrameFrozen(victim);
			attacker.sendSystemMessage(Component.literal(victim.getName().getString() + " is frame-frozen!"), true);
		} else {
			HIT_COMBOS.put(attackerId, new HitCombo(victim, count));
		}
	}

	private static int projectionStage(ServerPlayer player) {
		Projection projection = PROJECTIONS.get(player.getUUID());
		if (projection == null) return 0;
		return Math.min(8, (int) ((player.level().getServer().getTickCount() - projection.startedAt()) / 20L) + 1);
	}

	private static void endProjection(ServerPlayer player) {
		PROJECTIONS.remove(player.getUUID());
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) speed.removeModifier(PROJECTION_SPEED_ID);
	}

	static void clear(ServerPlayer player) {
		PROJECTIONS.remove(player.getUUID());
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(NATURAL_SPEED_ID);
			speed.removeModifier(PROJECTION_SPEED_ID);
		}
		FREEZE_ARMED.remove(player.getUUID());
		HIT_COMBOS.remove(player.getUUID());
		COLLISION_FROZEN.remove(player.getUUID());
		FRAME_FROZEN.entrySet().removeIf(entry -> {
			if (entry.getValue().owner() != player) return false;
			entry.getValue().target().removeEffect(MobEffects.SLOWNESS);
			return true;
		});
	}

	private static boolean isNaoya(ServerPlayer player) {
		return player.isAlive() && TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	private record Projection(long startedAt, int stage) {
		private long expiresAt() { return startedAt + PROJECTION_DURATION_TICKS; }
	}
	private record HitCombo(LivingEntity target, int hits) { }
	private record FrameFrozen(ServerPlayer owner, LivingEntity target, long expiresAt) { }
}
