package com.jjkmod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class SatoruGojoTechnique {
	private static final int BLUE_COST = 40;
	private static final int RED_COST = 40;
	private static final int BLUE_DURATION_TICKS = 200;
	private static final int BLUE_PULL_DURATION_TICKS = 60;
	private static final double BLUE_RANGE = 20.0;
	private static final double BLUE_RADIUS = 10.0;
	private static final double RED_RANGE = 40.0;
	private static final double RED_SPEED_PER_TICK = 0.2;
	private static final Map<UUID, BlueOrb> BLUE_ORBS = new HashMap<>();
	private static final Map<UUID, RedOrb> RED_ORBS = new HashMap<>();
	private static final Map<UUID, Long> LAST_ATTACK_TICKS = new HashMap<>();
	private static final Map<UUID, Long> LAST_INFINITY_DRAIN_TICKS = new HashMap<>();
	private static final Map<UUID, Long> LAST_RCT_TICKS = new HashMap<>();
	private static final Map<UUID, Long> LAST_SIX_EYES_TICKS = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("satoru_gojo"), Component.literal("Satoru Gojo"),
			Component.literal("The strongest sorcerer, wielding limitless space and devastating reversal."),
			Component.literal("110 CE. Infinity blocks hits up to 20 damage by spending 2 CE per damage point, except during the 1-second vulnerability after attacking. Outside combat, it drains 1 CE per second. Reverse Cursed Technique automatically restores 1 health per second below 10 health for 2 CE. Six Eyes regenerates 5 CE every 2 seconds. Enhanced Perception outlines entities within 50 blocks for Gojo only."),
			110,
			java.util.List.of(
					new Ability(JJK.id("lapse_blue"), Component.literal("Lapse: Blue"),
							Component.literal("Create a movable orb up to 20 blocks away for 10 seconds. It pulls nearby entities for 3 seconds, deals 2 damage per second to entities within it, and destroys blocks within 1 block. Costs 40 CE. Activate again to cancel."),
							Items.ENDER_EYE, BLUE_COST, 0,
							player -> BLUE_ORBS.containsKey(player.getUUID()) || blueTarget(player) != null,
							Component.literal("Look toward a location within 20 blocks."),
							SatoruGojoTechnique::activateBlue, TechniqueVfx::blueActivation, null),
					new Ability(JJK.id("reversal_red"), Component.literal("Reversal: Red"),
							Component.literal("Fire a bright sphere up to 40 blocks at 4 blocks per second. Direct hits deal 9 damage; entities within 2 blocks take 5 damage and are blasted upward and away. Costs 40 CE."),
							Items.FIRE_CHARGE, RED_COST, 0,
							player -> !RED_ORBS.containsKey(player.getUUID()),
							Component.literal("Your Reversal: Red sphere is still in flight."),
							SatoruGojoTechnique::launchRed, TechniqueVfx::redActivation, null)),
			SatoruGojoTechnique::tickPassive);

	private SatoruGojoTechnique() { }

	private static void tickPassive(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		UUID id = player.getUUID();
		if (tick - LAST_ATTACK_TICKS.getOrDefault(id, Long.MIN_VALUE / 2) >= 20L
				&& tick - LAST_INFINITY_DRAIN_TICKS.getOrDefault(id, -20L) >= 20L) {
			int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
			if (energy > 0) {
				JJK.setCursedEnergy(player, energy - 1, TECHNIQUE.maxCursedEnergy());
				LAST_INFINITY_DRAIN_TICKS.put(id, tick);
			}
		}

		if (player.getHealth() < 10.0f && player.getHealth() < player.getMaxHealth()
				&& tick - LAST_RCT_TICKS.getOrDefault(id, -20L) >= 20L) {
			int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
			if (energy >= 2) {
				JJK.setCursedEnergy(player, energy - 2, TECHNIQUE.maxCursedEnergy());
				player.heal(1.0f);
				LAST_RCT_TICKS.put(id, tick);
			}
		}

		if (tick - LAST_SIX_EYES_TICKS.getOrDefault(id, 0L) >= 40L) {
			int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
			if (energy < TECHNIQUE.maxCursedEnergy()) {
				JJK.setCursedEnergy(player, energy + 5, TECHNIQUE.maxCursedEnergy());
			}
			LAST_SIX_EYES_TICKS.put(id, tick);
		}
	}

	private static Vec3 blueTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(BLUE_RANGE));
		BlockHitResult blockHit = player.level().clip(new ClipContext(eye, end,
				ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		return blockHit.getType() == BlockHitResult.Type.MISS ? end : blockHit.getLocation();
	}

	private static void activateBlue(ServerPlayer player) {
		BlueOrb existing = BLUE_ORBS.remove(player.getUUID());
		if (existing != null) {
			player.sendSystemMessage(Component.literal("Lapse: Blue cancelled."), true);
			return;
		}
		long tick = player.level().getServer().getTickCount();
		Vec3 target = blueTarget(player);
		BLUE_ORBS.put(player.getUUID(), new BlueOrb((ServerLevel) player.level(), target, tick));
		destroyNearbyBlocks((ServerLevel) player.level(), target);
		player.sendSystemMessage(Component.literal("Lapse: Blue activated. Look around to move the orb."), true);
	}

	private static void launchRed(ServerPlayer player) {
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 position = player.getEyePosition().add(direction.scale(0.8));
		RED_ORBS.put(player.getUUID(), new RedOrb((ServerLevel) player.level(), position, direction,
				player.level().getServer().getTickCount()));
		player.sendSystemMessage(Component.literal("Reversal: Red!"), true);
	}

	static void tickServer(MinecraftServer server) {
		long tick = server.getTickCount();
		Iterator<Map.Entry<UUID, BlueOrb>> blueIterator = BLUE_ORBS.entrySet().iterator();
		while (blueIterator.hasNext()) {
			var entry = blueIterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			BlueOrb orb = entry.getValue();
			if (owner == null || !owner.isAlive() || owner.level() != orb.level()
					|| !isGojo(owner) || JJK.isTechniqueDisabled(owner)
					|| tick - orb.startedAt() >= BLUE_DURATION_TICKS) {
				blueIterator.remove();
				continue;
			}

			Vec3 target = blueTarget(owner);
			if (target != null) orb.setPosition(target);
			if (tick % 5L == 0L) {
				TechniqueVfx.blueOrb(orb.level(), orb.position(), tick);
				destroyNearbyBlocks(orb.level(), orb.position());
			}

			for (LivingEntity entity : orb.level().getEntitiesOfClass(LivingEntity.class,
					new net.minecraft.world.phys.AABB(orb.position(), orb.position()).inflate(BLUE_RADIUS),
					entity -> entity != owner && entity.isAlive()
							&& entity.distanceToSqr(orb.position()) <= BLUE_RADIUS * BLUE_RADIUS)) {
				if (tick - orb.startedAt() < BLUE_PULL_DURATION_TICKS) {
					Vec3 pull = orb.position().subtract(entity.position()).normalize().scale(0.08);
					entity.setDeltaMovement(entity.getDeltaMovement().add(pull));
					if (entity instanceof ServerPlayer targetPlayer) {
						targetPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(targetPlayer));
					}
				}
				if (entity.distanceToSqr(orb.position()) <= 2.25
						&& tick - orb.lastDamage().getOrDefault(entity.getUUID(), Long.MIN_VALUE / 2) >= 20L) {
					if (entity.hurtServer(orb.level(), owner.damageSources().playerAttack(owner), 2.0f)) {
						orb.lastDamage().put(entity.getUUID(), tick);
					}
				}
			}
		}

		Iterator<Map.Entry<UUID, RedOrb>> redIterator = RED_ORBS.entrySet().iterator();
		while (redIterator.hasNext()) {
			var entry = redIterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			RedOrb orb = entry.getValue();
			if (owner == null || !owner.isAlive() || owner.level() != orb.level()
					|| !isGojo(owner) || JJK.isTechniqueDisabled(owner)
					|| tick - orb.startedAt() >= (long) (RED_RANGE / RED_SPEED_PER_TICK)) {
				redIterator.remove();
				continue;
			}

			orb.setPosition(orb.position().add(orb.direction().scale(RED_SPEED_PER_TICK)));
			TechniqueVfx.redOrb(orb.level(), orb.position());
			LivingEntity directHit = orb.level().getEntitiesOfClass(LivingEntity.class,
					new net.minecraft.world.phys.AABB(orb.position(), orb.position()).inflate(0.5),
					entity -> entity != owner && entity.isAlive()
							&& entity.getBoundingBox().distanceToSqr(orb.position()) <= 0.04)
					.stream().findFirst().orElse(null);
			if (directHit != null) {
				directHit.hurtServer(orb.level(), owner.damageSources().playerAttack(owner), 9.0f);
				redIterator.remove();
				continue;
			}

			var nearby = orb.level().getEntitiesOfClass(LivingEntity.class,
					new net.minecraft.world.phys.AABB(orb.position(), orb.position()).inflate(2.0),
					entity -> entity != owner && entity.isAlive()
							&& entity.getBoundingBox().distanceToSqr(orb.position()) <= 4.0);
			if (!nearby.isEmpty()) {
				for (LivingEntity entity : nearby) {
					Vec3 away = entity.position().subtract(orb.position()).normalize();
					entity.hurtServer(orb.level(), owner.damageSources().playerAttack(owner), 5.0f);
					entity.setDeltaMovement(entity.getDeltaMovement().add(away.x * 1.4, 0.85, away.z * 1.4));
					if (entity instanceof ServerPlayer targetPlayer) {
						targetPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(targetPlayer));
					}
				}
				redIterator.remove();
			}
		}
	}

	private static void destroyNearbyBlocks(ServerLevel level, Vec3 center) {
		BlockPos origin = BlockPos.containing(center);
		for (BlockPos position : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
			if (new Vec3(position.getX() + 0.5, position.getY() + 0.5, position.getZ() + 0.5)
					.distanceToSqr(center) <= 1.0 && !level.getBlockState(position).isAir()) {
				level.destroyBlock(position, false);
			}
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (!(victim instanceof ServerPlayer player) || amount <= 0.0f || !isGojo(player)
				|| JJK.isTechniqueDisabled(player)) return true;
		long tick = player.level().getServer().getTickCount();
		if (tick - LAST_ATTACK_TICKS.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2) < 20L) return true;
		if (amount > 20.0f) return true;
		int cost = (int) Math.ceil(amount * 2.0f);
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		if (energy < cost) return true;
		JJK.setCursedEnergy(player, energy - cost, TECHNIQUE.maxCursedEnergy());
		TechniqueVfx.infinityBlock(player);
		return false;
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (damageTaken > 0.0f && source.getEntity() instanceof ServerPlayer attacker && isGojo(attacker)) {
			LAST_ATTACK_TICKS.put(attacker.getUUID(), (long) attacker.level().getServer().getTickCount());
		}
	}

	static void clear(ServerPlayer player) {
		UUID id = player.getUUID();
		BLUE_ORBS.remove(id);
		RED_ORBS.remove(id);
		LAST_ATTACK_TICKS.remove(id);
		LAST_INFINITY_DRAIN_TICKS.remove(id);
		LAST_RCT_TICKS.remove(id);
		LAST_SIX_EYES_TICKS.remove(id);
	}

	static boolean isBlueActive(ServerPlayer player) {
		return BLUE_ORBS.containsKey(player.getUUID());
	}

	static void cancelBlue(ServerPlayer player) {
		BLUE_ORBS.remove(player.getUUID());
		player.sendSystemMessage(Component.literal("Lapse: Blue cancelled."), true);
	}

	private static boolean isGojo(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private static final class BlueOrb {
		private final ServerLevel level;
		private Vec3 position;
		private final long startedAt;
		private final Map<UUID, Long> lastDamage = new HashMap<>();
		private BlueOrb(ServerLevel level, Vec3 position, long startedAt) {
			this.level = level;
			this.position = position;
			this.startedAt = startedAt;
		}
		private ServerLevel level() { return level; }
		private Vec3 position() { return position; }
		private void setPosition(Vec3 position) { this.position = position; }
		private long startedAt() { return startedAt; }
		private Map<UUID, Long> lastDamage() { return lastDamage; }
	}

	private static final class RedOrb {
		private final ServerLevel level;
		private Vec3 position;
		private final Vec3 direction;
		private final long startedAt;
		private RedOrb(ServerLevel level, Vec3 position, Vec3 direction, long startedAt) {
			this.level = level;
			this.position = position;
			this.direction = direction;
			this.startedAt = startedAt;
		}
		private ServerLevel level() { return level; }
		private Vec3 position() { return position; }
		private void setPosition(Vec3 position) { this.position = position; }
		private Vec3 direction() { return direction; }
		private long startedAt() { return startedAt; }
	}
}
