package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class InoTakumaTechnique {
	private static final int KAICHI_COOLDOWN_TICKS = 280;
	private static final float KAICHI_DAMAGE = 6.0f;
	private static final float EMPOWERED_KAICHI_DAMAGE = 10.0f;
	private static final float CRITICAL_HEALTH = 7.0f;
	private static final float KIRIN_RECOVERY_HEALTH = 16.0f;
	private static final ThreadLocal<LivingEntity> APPLYING_REDUCED_DAMAGE = new ThreadLocal<>();
	private static final Map<UUID, MissileState> MISSILES = new HashMap<>();
	private static final Map<UUID, Long> REIKI_NEXT_DRAIN = new HashMap<>();
	private static final Map<UUID, Long> REIKI_LAST_DRAIN = new HashMap<>();
	private static final Map<UUID, Integer> KAICHI_HITS = new HashMap<>();
	private static final Map<UUID, Boolean> KIRIN_LOW_HEALTH = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("takuma_ino"), Component.literal("Takuma Ino"),
			Component.literal("A masked medium who channels the auspicious beasts through cursed energy."),
			Component.literal("60 CE. Masked Medium: wear any helmet to use abilities and passives. Kirin reduces incoming damage by 30% below 7 health; after recovering above 16 health, gain Slowness and Weakness I for 4 seconds and spend 5 CE. Ryu empowers every fifth successful Kaichi hit."),
			60,
			List.of(
					new Ability(JJK.id("kaichi"), Component.literal("Kaichi"),
							Component.literal("Launch a homing horn missile at the entity you are looking at for 6 damage. Every fifth successful hit deals 10 damage. Costs 15 CE; 14 second cooldown."),
							Items.TRIDENT, 15, KAICHI_COOLDOWN_TICKS,
							player -> hasHeadgear(player) && findTarget(player) != null,
							Component.literal("Wear a helmet and look directly at an entity to use Kaichi."),
							InoTakumaTechnique::launchKaichi, TechniqueVfx::kaichiLaunch, null),
					new Ability(JJK.id("reiki"), Component.literal("Reiki"),
							Component.literal("Covers you in cursed water, reducing incoming damage by 30% and granting Speed I. Drains 4 CE per second until depleted; costs 5 CE to activate and has no cooldown. Activate again to end it."),
							Items.HEART_OF_THE_SEA, 5, 0,
							InoTakumaTechnique::hasHeadgear,
							Component.literal("Wear a helmet to use Reiki."),
							InoTakumaTechnique::startReiki, TechniqueVfx::reiki, InoTakumaTechnique::stopReiki)),
			InoTakumaTechnique::applyPassive);

	private InoTakumaTechnique() { }

	private static void applyPassive(ServerPlayer player) {
		if (!player.isAlive() || !hasHeadgear(player)) {
			clear(player);
			return;
		}

		long tick = player.level().getServer().getTickCount();
		if (player.getHealth() < CRITICAL_HEALTH) {
			KIRIN_LOW_HEALTH.put(player.getUUID(), true);
		} else if (player.getHealth() > KIRIN_RECOVERY_HEALTH
				&& KIRIN_LOW_HEALTH.remove(player.getUUID()) != null) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 0, true, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, true, false, false));
			JJK.setCursedEnergy(player, player.getAttachedOrCreate(JJK.CURSED_ENERGY) - 5, TECHNIQUE.maxCursedEnergy());
			player.sendSystemMessage(Component.literal("Kirin's recovery strain consumed 5 CE."), true);
		}

		if (REIKI_NEXT_DRAIN.containsKey(player.getUUID())) {
			if (JJK.isTechniqueDisabled(player)) {
				stopReiki(player);
				return;
			}
			player.addEffect(new MobEffectInstance(MobEffects.SPEED, 2, 0, true, false, false));
			if (tick >= REIKI_NEXT_DRAIN.get(player.getUUID())) {
				int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
				if (energy <= 4) {
					REIKI_LAST_DRAIN.put(player.getUUID(), tick);
					JJK.setCursedEnergy(player, 0, TECHNIQUE.maxCursedEnergy());
					stopReiki(player);
					player.sendSystemMessage(Component.literal("Reiki ended: cursed energy depleted."), true);
				} else {
					JJK.setCursedEnergy(player, energy - 4, TECHNIQUE.maxCursedEnergy());
					REIKI_LAST_DRAIN.put(player.getUUID(), tick);
					REIKI_NEXT_DRAIN.put(player.getUUID(), tick + 20L);
				}
			}
		}
	}

	private static void launchKaichi(ServerPlayer player) {
		LivingEntity target = findTarget(player);
		if (target == null) return;
		Vec3 start = player.getEyePosition().add(player.getLookAngle().normalize().scale(0.8));
		long tick = player.level().getServer().getTickCount();
		MISSILES.put(player.getUUID(), new MissileState(target, start, tick));
	}

	private static LivingEntity findTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32.0),
				entity -> entity != player && entity.isAlive() && entity.position().subtract(eye).lengthSqr() <= 1024.0
						&& entity.position().subtract(eye).normalize().dot(look) > 0.985
						&& player.hasLineOfSight(entity))
				.stream().min((first, second) -> Double.compare(look.dot(first.position().subtract(eye)),
						look.dot(second.position().subtract(eye)))).orElse(null);
	}

	static void tickMissiles(MinecraftServer server) {
		for (var iterator = MISSILES.entrySet().iterator(); iterator.hasNext();) {
			var entry = iterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			MissileState missile = entry.getValue();
			if (owner == null || !owner.isAlive() || !missile.target.isAlive()
					|| missile.target.level() != owner.level() || server.getTickCount() - missile.startedAt >= 80L) {
				iterator.remove();
				continue;
			}

			Vec3 targetPosition = missile.target.getEyePosition();
			Vec3 direction = targetPosition.subtract(missile.position).normalize();
			missile.position = missile.position.add(direction.scale(0.9));
			int successfulHits = KAICHI_HITS.getOrDefault(owner.getUUID(), 0);
			boolean empowered = successfulHits % 5 == 4;
			ServerLevel level = (ServerLevel) owner.level();
			TechniqueVfx.kaichiMissile(level, missile.position, direction,
					(int) (server.getTickCount() - missile.startedAt),
					empowered);
			if (missile.position.distanceToSqr(targetPosition) <= 1.0) {
				float damage = empowered ? EMPOWERED_KAICHI_DAMAGE : KAICHI_DAMAGE;
				if (missile.target.hurtServer(level, owner.damageSources().playerAttack(owner), damage)) {
					KAICHI_HITS.put(owner.getUUID(), successfulHits + 1);
				}
				iterator.remove();
			}
		}
	}

	private static void startReiki(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		REIKI_NEXT_DRAIN.put(player.getUUID(), tick + 20L);
		player.sendSystemMessage(Component.literal("Reiki active. It drains 4 CE per second."), true);
	}

	private static void stopReiki(ServerPlayer player) {
		REIKI_NEXT_DRAIN.remove(player.getUUID());
		JJK.clearActiveMode(player, JJK.id("reiki"));
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (APPLYING_REDUCED_DAMAGE.get() == victim || amount <= 0.0f) return true;

		float multiplier = 1.0f;
		if (victim instanceof ServerPlayer player && isInoUsable(player)) {
			if (player.getHealth() < CRITICAL_HEALTH) multiplier *= 0.7f;
			if (REIKI_NEXT_DRAIN.containsKey(player.getUUID())) multiplier *= 0.7f;
		}
		if (multiplier >= 1.0f) return true;

		LivingEntity previousVictim = APPLYING_REDUCED_DAMAGE.get();
		APPLYING_REDUCED_DAMAGE.set(victim);
		try {
			victim.hurtServer((ServerLevel) victim.level(), source, amount * multiplier);
		} finally {
			if (previousVictim == null) APPLYING_REDUCED_DAMAGE.remove();
			else APPLYING_REDUCED_DAMAGE.set(previousVictim);
		}
		return false;
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (victim instanceof ServerPlayer player) {
			if (!player.isAlive()) {
				clear(player);
			} else if (damageTaken > 0.0f && player.getHealth() < CRITICAL_HEALTH && isInoUsable(player)) {
				KIRIN_LOW_HEALTH.put(player.getUUID(), true);
			}
		}
	}

	static boolean hasHeadgear(Player player) {
		return !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
	}

	private static boolean isInoUsable(ServerPlayer player) {
		return hasHeadgear(player) && !JJK.isTechniqueDisabled(player)
				&& TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	static boolean isReikiActive(ServerPlayer player) {
		return REIKI_NEXT_DRAIN.containsKey(player.getUUID()) && isInoUsable(player);
	}

	static boolean shouldSuspendRegeneration(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		Long lastDrain = REIKI_LAST_DRAIN.get(player.getUUID());
		if (lastDrain != null && lastDrain < tick) REIKI_LAST_DRAIN.remove(player.getUUID());
		return isReikiActive(player) || lastDrain != null && lastDrain == tick;
	}

	static void clear(ServerPlayer player) {
		UUID playerId = player.getUUID();
		MISSILES.remove(playerId);
		stopReiki(player);
		REIKI_LAST_DRAIN.remove(playerId);
		KAICHI_HITS.remove(playerId);
		KIRIN_LOW_HEALTH.remove(playerId);
	}

	private static final class MissileState {
		private final LivingEntity target;
		private Vec3 position;
		private final long startedAt;

		private MissileState(LivingEntity target, Vec3 position, long startedAt) {
			this.target = target;
			this.position = position;
			this.startedAt = startedAt;
		}
	}
}
