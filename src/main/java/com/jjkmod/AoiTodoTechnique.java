package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AoiTodoTechnique {
	private static final double BOOGIE_WOOGIE_RANGE = 20.0;
	private static final double REMOTE_SWAP_RANGE = 64.0;
	private static final double BROTHERLY_BOND_RADIUS = 6.0;
	private static final int REMOTE_MARK_DURATION_TICKS = 300;
	private static final ThreadLocal<LivingEntity> APPLYING_MELEE_BONUS = new ThreadLocal<>();
	private static final Map<UUID, RemoteMark> REMOTE_MARKS = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("aoi_todo"), Component.literal("Aoi Todo"),
			Component.literal("A powerful close-combat fighter who swaps places with targets and objects."),
			Component.literal("80 CE. Extreme Physique increases melee damage by 15%. Inanimate Exchange lets Boogie Woogie target any dropped item, regardless of who dropped it. Brotherly Bond manifests a 6-block radius; its team-member effect was not included in the supplied description."),
			80,
			List.of(
					new Ability(JJK.id("boogie_woogie"), Component.literal("Boogie Woogie"),
							Component.literal("Swap positions with the entity or dropped item you are looking at, up to 20 blocks away. Costs 5 CE; no cooldown."),
							Items.NOTE_BLOCK, 5, 0,
							player -> findLookedAt(player, BOOGIE_WOOGIE_RANGE) != null,
							Component.literal("Look at an entity or dropped item within 20 blocks."),
							AoiTodoTechnique::boogieWoogie, TechniqueVfx::boogieWoogie, null),
					new Ability(JJK.id("remote_swap"), Component.literal("Remote Swap"),
							Component.literal("Look at a target and activate to mark it. Look at a second target and activate again to swap their positions. Marks last 15 seconds. Costs 5 CE per activation; no cooldown."),
							Items.ENDER_EYE, 5, 0,
							player -> findLookedAt(player, REMOTE_SWAP_RANGE) != null,
							Component.literal("Look at an entity within 64 blocks to mark or swap targets."),
							AoiTodoTechnique::remoteSwap, TechniqueVfx::remoteSwap, null)),
			AoiTodoTechnique::tickPassive);

	private AoiTodoTechnique() { }

	private static void tickPassive(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		RemoteMark mark = REMOTE_MARKS.get(player.getUUID());
		if (mark != null && (tick >= mark.expiresAt() || !mark.entity().isAlive()
				|| mark.entity().level() != player.level())) {
			REMOTE_MARKS.remove(player.getUUID());
			player.sendSystemMessage(Component.literal("Remote Swap mark expired."), true);
		}
		if (tick % 20L == 0L) {
			TechniqueVfx.brotherlyBond(player, BROTHERLY_BOND_RADIUS);
		}
	}

	private static void boogieWoogie(ServerPlayer player) {
		Entity target = findLookedAt(player, BOOGIE_WOOGIE_RANGE);
		if (target == null) return;
		swapPositions(player, target);
		player.sendSystemMessage(Component.literal("Boogie Woogie!"), true);
	}

	private static void remoteSwap(ServerPlayer player) {
		Entity target = findLookedAt(player, REMOTE_SWAP_RANGE);
		if (target == null) return;

		RemoteMark mark = REMOTE_MARKS.get(player.getUUID());
		long tick = player.level().getServer().getTickCount();
		if (mark == null || tick >= mark.expiresAt() || !mark.entity().isAlive()
				|| mark.entity().level() != player.level()) {
			REMOTE_MARKS.put(player.getUUID(),
					new RemoteMark(target, tick + REMOTE_MARK_DURATION_TICKS));
			player.sendSystemMessage(Component.literal("Remote Swap marked " + target.getName().getString()
					+ " for 15 seconds."), true);
			TechniqueVfx.remoteSwap(player);
			return;
		}
		if (mark.entity() == target) {
			REMOTE_MARKS.remove(player.getUUID());
			player.sendSystemMessage(Component.literal("Remote Swap mark cleared."), true);
			return;
		}

		REMOTE_MARKS.remove(player.getUUID());
		swapPositions(mark.entity(), target);
		player.sendSystemMessage(Component.literal("Remote Swap!"), true);
		TechniqueVfx.remoteSwap(player);
	}

	private static Entity findLookedAt(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(range));
		return player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(range),
				entity -> entity != player && entity.isAlive()
						&& entity.getBoundingBox().inflate(0.2).clip(eye, end).isPresent())
				.stream().min((first, second) -> Double.compare(
						first.getBoundingBox().getCenter().distanceToSqr(eye),
						second.getBoundingBox().getCenter().distanceToSqr(eye))).orElse(null);
	}

	private static void swapPositions(Entity first, Entity second) {
		Vec3 firstPosition = first.position();
		Vec3 secondPosition = second.position();
		teleport(first, secondPosition);
		teleport(second, firstPosition);
		ServerLevel level = (ServerLevel) first.level();
		TechniqueVfx.swapImpact(level, firstPosition);
		TechniqueVfx.swapImpact(level, secondPosition);
	}

	private static void teleport(Entity entity, Vec3 position) {
		if (entity instanceof ServerPlayer player) {
			player.teleportTo(position.x, position.y, position.z);
		} else {
			entity.teleportTo(position.x, position.y, position.z);
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0.0f || APPLYING_MELEE_BONUS.get() == victim
				|| !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isAoi(attacker)) return true;

		LivingEntity previousVictim = APPLYING_MELEE_BONUS.get();
		APPLYING_MELEE_BONUS.set(victim);
		try {
			victim.hurtServer((ServerLevel) victim.level(), source, amount * 1.15f);
		} finally {
			if (previousVictim == null) APPLYING_MELEE_BONUS.remove();
			else APPLYING_MELEE_BONUS.set(previousVictim);
		}
		return false;
	}

	static void clear(ServerPlayer player) {
		REMOTE_MARKS.remove(player.getUUID());
	}

	private static boolean isAoi(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	private record RemoteMark(Entity entity, long expiresAt) { }
}
