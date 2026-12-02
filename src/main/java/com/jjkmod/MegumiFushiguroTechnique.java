package com.jjkmod;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MegumiFushiguroTechnique {
	private static final int DIVINE_DOGS_COOLDOWN = 400;
	private static final int NUE_COOLDOWN = 280;
	private static final int TOAD_COOLDOWN = 160;
	private static final int RABBIT_ESCAPE_COOLDOWN = 220;
	private static final int MAX_ELEPHANT_COOLDOWN = 560;
	private static final int ROUND_DEER_COOLDOWN = 420;
	private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<String> SELECTED_SHIKIGAMI =
			AttachmentRegistry.create(JJK.id("megumi_selected_shikigami"),
					builder -> builder.persistent(Codec.STRING).initializer(() -> "divine_dogs")
							.copyOnDeath());
	private static final Map<UUID, NueFlight> NUE_FLIGHTS = new HashMap<>();
	private static final Map<UUID, RabbitSwarm> RABBIT_SWARMS = new HashMap<>();
	private static final Map<UUID, DeerRitual> DEER_RITUALS = new HashMap<>();
	private static final Map<UUID, PullState> TOAD_PULLS = new HashMap<>();
	private static final Map<UUID, ElephantFall> ELEPHANTS = new HashMap<>();
	private static final Map<UUID, SummonInfo> SUMMONS = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("megumi_fushiguro"), Component.literal("Megumi Fushiguro"),
			Component.literal("Summon and command shikigami through the Ten Shadows Technique."),
			Component.literal("Shadow Dismissal restores 40 CE when dismissing your active shikigami. Shadow Selection opens a menu to choose Divine Dogs (20 CE), Nue (15 CE), Toad (5 CE), Rabbit Escape (5 CE), Max Elephant (30 CE), or Round Deer (20 CE). Shikigami Summon calls your selected summon; its cooldown depends on the selected shikigami."),
			100,
			List.of(
					new Ability(JJK.id("shadow_selection"), Component.literal("Shadow Selection"),
							Component.literal("Choose a shikigami or dismiss all active summons to recover 40 CE. No CE; no cooldown."),
							Items.ENDER_EYE, 0, 0, player -> true, Component.empty(),
							MegumiFushiguroTechnique::openSelection, MegumiFushiguroTechnique::selectionEffect, null),
					new Ability(JJK.id("shikigami_summon"), Component.literal("Shikigami Summon"),
							Component.literal("Summon the selected shikigami. CE cost and cooldown depend on your selection."),
							Items.SPAWNER, 0, 0, player -> true, Component.empty(),
							player -> { }, MegumiFushiguroTechnique::summonEffect, null)),
			player -> { });

	private MegumiFushiguroTechnique() { }

	public static void openSelection(ServerPlayer player) {
		MegumiSelectionMenu.open(player);
	}

	static void select(ServerPlayer player, Shikigami shikigami) {
		player.setAttached(SELECTED_SHIKIGAMI, shikigami.id);
		player.sendSystemMessage(Component.literal("Selected shikigami: " + shikigami.displayName + "."), true);
	}

	private static void selectionEffect(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 0.1, player.getZ(),
				10, 0.45, 0.08, 0.45, 0.02);
	}

	private static void summonEffect(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 0.2, player.getZ(),
				18, 0.8, 0.2, 0.8, 0.04);
	}

	static boolean summonSelected(ServerPlayer player) {
		Shikigami shikigami = selected(player);
		Identifier cooldownId = JJK.id("megumi_" + shikigami.id);
		int remaining = JJK.cooldownRemaining(player, cooldownId);
		if (remaining > 0) {
			player.sendSystemMessage(Component.literal(shikigami.displayName + " is still recharging."), true);
			return false;
		}
		if (JJK.isTechniqueDisabled(player)) return false;
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		if (energy < shikigami.cost) {
			player.sendSystemMessage(Component.literal("Not enough CE: " + shikigami.displayName + " needs "
					+ shikigami.cost + ", you have " + energy + "."), true);
			return false;
		}
		if (!canSummon(player, shikigami)) return false;

		JJK.setCursedEnergy(player, energy - shikigami.cost, TECHNIQUE.maxCursedEnergy());
		JJK.setCustomCooldown(player, cooldownId, 1, shikigami.cooldown);
		switch (shikigami) {
			case DIVINE_DOGS -> summonDivineDogs(player);
			case NUE -> summonNue(player);
			case TOAD -> summonToad(player);
			case RABBIT_ESCAPE -> summonRabbits(player);
			case MAX_ELEPHANT -> summonElephant(player);
			case ROUND_DEER -> summonRoundDeer(player);
		}
		summonEffect(player);
		return true;
	}

	private static boolean canSummon(ServerPlayer player, Shikigami shikigami) {
		if (shikigami == Shikigami.DIVINE_DOGS
				&& (!summons(player, "divine_dog").isEmpty() || !summons(player, "totality").isEmpty())) {
			player.sendSystemMessage(Component.literal("Your Divine Dogs are already summoned. Dismiss them before summoning again."), true);
			return false;
		}
		if (shikigami == Shikigami.NUE && NUE_FLIGHTS.containsKey(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Nue is already active."), true);
			return false;
		}
		if (shikigami == Shikigami.RABBIT_ESCAPE && RABBIT_SWARMS.containsKey(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Rabbit Escape is already active."), true);
			return false;
		}
		if (shikigami == Shikigami.ROUND_DEER && DEER_RITUALS.containsKey(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Round Deer is already active."), true);
			return false;
		}
		if (shikigami == Shikigami.TOAD && TOAD_PULLS.containsKey(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Toad is already pulling a target."), true);
			return false;
		}
		if (shikigami == Shikigami.TOAD && findLookedAt(player, 20.0) == null
				&& player.pick(20.0, 0.0f, false).getType() != HitResult.Type.BLOCK) {
			player.sendSystemMessage(Component.literal("Look at an entity or a block within 20 blocks for Toad."), true);
			return false;
		}
		if (shikigami == Shikigami.RABBIT_ESCAPE && findLookedAt(player, 24.0) == null) {
			player.sendSystemMessage(Component.literal("Look directly at a target within 24 blocks for Rabbit Escape."), true);
			return false;
		}
		return true;
	}

	private static void summonDivineDogs(ServerPlayer player) {
		ServerLevel level = player.level();
		for (int index = 0; index < 2; index++) {
			Mob dog = EntityTypeFactory.createMob(level, "wolf");
			if (dog == null) continue;
			((TamableAnimal) dog).tame(player);
			dog.setCustomName(Component.literal("Divine Dog"));
			dog.setCustomNameVisible(true);
			dog.getAttribute(Attributes.MAX_HEALTH).setBaseValue(14.0);
			dog.setHealth(14.0f);
			dog.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4.0);
			dog.setPos(player.getX() + (index == 0 ? 1.2 : -1.2), player.getY(), player.getZ() + 0.5);
			tagSummon(dog, player, "divine_dog");
			level.addFreshEntity(dog);
		}
		player.sendSystemMessage(Component.literal("Divine Dogs, attack your target!"), true);
	}

	private static void summonNue(ServerPlayer player) {
		ServerLevel level = player.level();
		Mob nue = EntityTypeFactory.createMob(level, "phantom");
		if (nue == null) return;
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 start = player.position().subtract(direction.scale(0.7)).add(0.0, 2.0, 0.0);
		nue.setNoAi(true);
		nue.setNoGravity(true);
		nue.setCustomName(Component.literal("Nue"));
		nue.setCustomNameVisible(true);
		nue.setPos(start.x, start.y, start.z);
		tagSummon(nue, player, "nue");
		level.addFreshEntity(nue);
		NUE_FLIGHTS.put(player.getUUID(), new NueFlight(level, nue, direction,
			player.level().getServer().getTickCount() + 60L, new HashSet<>()));
		player.sendSystemMessage(Component.literal("Nue surges forward. Jump while it is active to ride it."), true);
	}

	private static void summonToad(ServerPlayer player) {
		ServerLevel level = player.level();
		LivingEntity target = findLookedAt(player, 20.0);
		HitResult hit = player.pick(20.0, 0.0f, false);
		Vec3 spawnAt;
		if (target != null) {
			spawnAt = player.position().add(new Vec3(player.getLookAngle().z, 0.0, -player.getLookAngle().x)
					.normalize().scale(1.2));
		} else if (hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
			spawnAt = blockHit.getLocation();
		} else {
			player.sendSystemMessage(Component.literal("Look at an entity or a block within 20 blocks for Toad."), true);
			return;
		}

		Mob toad = EntityTypeFactory.createMob(level, "frog");
		if (toad == null) return;
		toad.setNoAi(true);
		toad.setCustomName(Component.literal("Toad"));
		toad.setCustomNameVisible(true);
		toad.setPos(spawnAt.x, spawnAt.y, spawnAt.z);
		tagSummon(toad, player, "toad");
		level.addFreshEntity(toad);

		if (target != null) {
			TOAD_PULLS.put(player.getUUID(), new PullState(level, target, toad,
					player.level().getServer().getTickCount() + 40L));
			player.sendSystemMessage(Component.literal("Toad's tongue pulls " + target.getName().getString() + " toward you."), true);
		} else {
			TOAD_PULLS.put(player.getUUID(), new PullState(level, player, toad,
					player.level().getServer().getTickCount() + 40L));
			player.sendSystemMessage(Component.literal("Toad's tongue pulls you to the targeted block."), true);
		}
	}

	private static void summonRabbits(ServerPlayer player) {
		LivingEntity target = findLookedAt(player, 24.0);
		if (target == null) {
			player.sendSystemMessage(Component.literal("Look directly at a target within 24 blocks for Rabbit Escape."), true);
			return;
		}
		ServerLevel level = player.level();
		List<Mob> rabbits = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			Mob rabbit = EntityTypeFactory.createMob(level, "rabbit");
			if (rabbit == null) continue;
			rabbit.setCustomName(Component.literal("Rabbit Escape"));
			rabbit.setNoAi(true);
			rabbit.setNoGravity(true);
			rabbit.setPos(target.getX() + (i % 5 - 2) * 0.7, target.getY(), target.getZ() + (i / 5 == 0 ? -1.0 : 1.0));
			tagSummon(rabbit, player, "rabbit");
			level.addFreshEntity(rabbit);
			rabbits.add(rabbit);
		}
		RABBIT_SWARMS.put(player.getUUID(), new RabbitSwarm(level, target, rabbits,
				player.level().getServer().getTickCount() + 120L, 0L));
		level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 0.4, target.getZ(),
				120, 1.2, 0.3, 1.2, 0.08);
		player.sendSystemMessage(Component.literal("Rabbit Escape swarms " + target.getName().getString() + "!"), true);
	}

	private static void summonElephant(ServerPlayer player) {
		ServerLevel level = player.level();
		HitResult hit = player.pick(20.0, 0.0f, false);
		Vec3 point = hit.getType() == HitResult.Type.MISS
				? player.getEyePosition().add(player.getLookAngle().scale(12.0)) : hit.getLocation();
		Mob elephant = EntityTypeFactory.createMob(level, "ravager");
		if (elephant == null) return;
		elephant.setNoAi(true);
		elephant.setCustomName(Component.literal("Max Elephant"));
		elephant.setCustomNameVisible(true);
		elephant.setPos(point.x, point.y + 12.0, point.z);
		elephant.setDeltaMovement(0.0, -0.15, 0.0);
		tagSummon(elephant, player, "max_elephant");
		level.addFreshEntity(elephant);
		ELEPHANTS.put(elephant.getUUID(), new ElephantFall(level, player.getUUID(),
				player.level().getServer().getTickCount() + 100L));
	}

	private static void summonRoundDeer(ServerPlayer player) {
		ServerLevel level = player.level();
		Mob deer = EntityTypeFactory.createMob(level, "mooshroom");
		if (deer == null) return;
		deer.setNoAi(true);
		deer.setCustomName(Component.literal("Round Deer"));
		deer.setCustomNameVisible(true);
		deer.setPos(player.getX(), player.getY(), player.getZ() - 1.5);
		tagSummon(deer, player, "round_deer");
		level.addFreshEntity(deer);
		long now = player.level().getServer().getTickCount();
		DEER_RITUALS.put(player.getUUID(), new DeerRitual(level, deer, player.position(), now + 200L, now));
		player.sendSystemMessage(Component.literal("Round Deer heals and restores CE in a 7-block radius for 10 seconds."), true);
	}

	public static void tickServer(MinecraftServer server, long tick) {
		Iterator<Map.Entry<UUID, SummonInfo>> summonIterator = SUMMONS.entrySet().iterator();
		while (summonIterator.hasNext()) {
			SummonInfo summon = summonIterator.next().getValue();
			ServerPlayer owner = server.getPlayerList().getPlayer(summon.ownerId());
			if (owner == null || !owner.isAlive() || !isMegumi(owner) || JJK.isTechniqueDisabled(owner)
					|| !summon.entity().isAlive()) {
				summon.entity().discard();
				summonIterator.remove();
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (isMegumi(player) && !JJK.isTechniqueDisabled(player)) {
				tickDivineDogs(player);
				tickNue(player);
			}
		}
		tickNueFlights(tick);
		tickRabbitSwarms(tick);
		tickDeerRituals(server, tick);
		tickToadPulls(tick);
		tickElephants(tick);
	}

	private static void tickDivineDogs(ServerPlayer player) {
		List<Mob> dogs = summons(player, "divine_dog");
		LivingEntity target = findLookedAt(player, 24.0);
		if (dogs.size() == 1 && !"totality".equals(SUMMONS.get(dogs.getFirst().getUUID()).kind())) {
			Mob survivor = dogs.getFirst();
			SUMMONS.put(survivor.getUUID(), new SummonInfo(player.getUUID(), (ServerLevel) player.level(), survivor, "totality"));
			survivor.setCustomName(Component.literal("Divine Dog: Totality"));
			survivor.getAttribute(Attributes.MAX_HEALTH).setBaseValue(18.0);
			survivor.setHealth(18.0f);
			survivor.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6.0);
			survivor.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(
					survivor.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 1.25);
			player.sendSystemMessage(Component.literal("Divine Dog: Totality inherits its fallen partner's power!"), true);
		}
		List<Mob> activeDogs = summons(player, "divine_dog");
		activeDogs.addAll(summons(player, "totality"));
		for (Mob dog : activeDogs) {
			if (target != null && !dog.isAlliedTo(target)) dog.setTarget(target);
			else if (dog.getTarget() != null && !dog.getTarget().isAlive()) dog.setTarget(null);
		}
	}

	private static void tickNue(ServerPlayer player) {
		NueFlight flight = NUE_FLIGHTS.get(player.getUUID());
		if (flight == null || !flight.entity().isAlive()) return;
		var input = player.getLastClientInput();
		if (player.getVehicle() == null && input != null && input.jump() && player.distanceToSqr(flight.entity()) < 36.0) {
			player.startRiding(flight.entity());
		}
	}

	private static void tickNueFlights(long tick) {
		Iterator<Map.Entry<UUID, NueFlight>> iterator = NUE_FLIGHTS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			NueFlight flight = entry.getValue();
			ServerPlayer owner = flight.level().getServer().getPlayerList().getPlayer(entry.getKey());
			if (owner == null || !isMegumi(owner) || tick >= flight.expiresAt() || !flight.entity().isAlive()) {
				flight.entity().discard();
				iterator.remove();
				continue;
			}
			Vec3 position = flight.entity().position().add(flight.direction().scale(0.25)).add(0.0, 0.035, 0.0);
			flight.entity().setPos(position.x, position.y, position.z);
			flight.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, position.x, position.y, position.z,
					5, 0.35, 0.3, 0.35, 0.03);
			AABB hitBox = flight.entity().getBoundingBox().inflate(0.5);
			for (LivingEntity victim : flight.level().getEntitiesOfClass(LivingEntity.class, hitBox,
					entity -> entity != owner && entity.isAlive() && !entity.isAlliedTo(owner)
							&& !flight.hitEntities().contains(entity.getUUID()))) {
				flight.hitEntities().add(victim.getUUID());
				victim.hurtServer(flight.level(), owner.damageSources().magic(), 7.0f);
				victim.setRemainingFireTicks(140);
				victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 140, 1));
				victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 140, 0));
			}
		}
	}

	private static void tickRabbitSwarms(long tick) {
		Iterator<Map.Entry<UUID, RabbitSwarm>> iterator = RABBIT_SWARMS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			RabbitSwarm swarm = entry.getValue();
			ServerPlayer owner = swarm.level().getServer().getPlayerList().getPlayer(entry.getKey());
			if (owner == null || !isMegumi(owner) || !swarm.target().isAlive() || tick >= swarm.expiresAt()) {
				swarm.rabbits().forEach(Entity::discard);
				iterator.remove();
				continue;
			}
			for (int index = 0; index < swarm.rabbits().size(); index++) {
				Mob rabbit = swarm.rabbits().get(index);
				if (!rabbit.isAlive()) continue;
				double angle = tick * 0.22 + index * Math.PI * 2.0 / swarm.rabbits().size();
				rabbit.setPos(swarm.target().getX() + Math.cos(angle) * 1.2,
						swarm.target().getY(), swarm.target().getZ() + Math.sin(angle) * 1.2);
				if (tick % 20L == 0L) ((ServerLevel) swarm.level()).sendParticles(ParticleTypes.CLOUD,
						rabbit.getX(), rabbit.getY() + 0.3, rabbit.getZ(), 2, 0.2, 0.1, 0.2, 0.02);
			}
			swarm.target().addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 2, 0, true, true, true));
			swarm.target().addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 2, 2, true, true, true));
			if (tick - swarm.lastDamageTick() >= 20L) {
				swarm.target().hurtServer(swarm.level(), owner.damageSources().magic(), 0.5f);
				RABBIT_SWARMS.put(entry.getKey(), new RabbitSwarm(swarm.level(), swarm.target(), swarm.rabbits(),
						swarm.expiresAt(), tick));
			}
			owner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 2, 0, true, false, false));
		}
	}

	private static void tickDeerRituals(MinecraftServer server, long tick) {
		Iterator<Map.Entry<UUID, DeerRitual>> iterator = DEER_RITUALS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			DeerRitual ritual = entry.getValue();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			if (owner == null || !isMegumi(owner) || tick >= ritual.expiresAt() || !ritual.deer().isAlive()) {
				ritual.deer().discard();
				iterator.remove();
				continue;
			}
			for (ServerPlayer nearby : ritual.level().players()) {
				if (nearby.distanceToSqr(ritual.center()) > 49.0) continue;
				if (tick % 20L == 0L && nearby.getHealth() < nearby.getMaxHealth()) nearby.heal(1.0f);
				if (tick - ritual.lastEnergyTick() >= 80L) {
					int maximum = TechniqueRegistry.find(Identifier.tryParse(nearby.getAttachedOrCreate(JJK.TECHNIQUE)))
							.map(Technique::maxCursedEnergy).orElse(0);
					int energy = nearby.getAttachedOrCreate(JJK.CURSED_ENERGY);
					if (maximum > 0 && energy < maximum && !JJK.isTechniqueDisabled(nearby)) {
						JJK.setCursedEnergy(nearby, energy + 1, maximum);
					}
				}
			}
			if (tick - ritual.lastEnergyTick() >= 80L) {
				DEER_RITUALS.put(entry.getKey(), new DeerRitual(ritual.level(), ritual.deer(),
						ritual.center(), ritual.expiresAt(), tick));
			}
		}
	}

	private static void tickToadPulls(long tick) {
		Iterator<Map.Entry<UUID, PullState>> iterator = TOAD_PULLS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			PullState pull = entry.getValue();
			ServerPlayer owner = pull.level().getServer().getPlayerList().getPlayer(entry.getKey());
			if (owner == null || !isMegumi(owner) || !pull.target().isAlive() || tick >= pull.expiresAt()
					|| !pull.toad().isAlive()) {
				pull.toad().discard();
				iterator.remove();
				continue;
			}
			Vec3 destination = pull.toad().position();
			Vec3 difference = destination.subtract(pull.target().position());
			if (difference.lengthSqr() < 1.0) {
				pull.toad().discard();
				iterator.remove();
				continue;
			}
			Vec3 velocity = difference.normalize().scale(0.65);
			pull.target().setDeltaMovement(velocity.x, Math.max(0.15, velocity.y + 0.2), velocity.z);
			pull.level().sendParticles(ParticleTypes.SPLASH, pull.toad().getX(), pull.toad().getY() + 0.8,
					pull.toad().getZ(), 3, 0.25, 0.25, 0.25, 0.03);
		}
	}

	private static void tickElephants(long tick) {
		Iterator<Map.Entry<UUID, ElephantFall>> iterator = ELEPHANTS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			Entity entity = entry.getValue().level().getEntity(entry.getKey());
			if (!(entity instanceof Mob elephant) || !elephant.isAlive()) {
				iterator.remove();
				continue;
			}
			if (elephant.onGround() || tick >= entry.getValue().expiresAt()) {
				Vec3 center = elephant.position();
				((ServerLevel) elephant.level()).sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.5, center.z, 1,
						0, 0, 0, 0);
				for (LivingEntity victim : elephant.level().getEntitiesOfClass(LivingEntity.class,
						elephant.getBoundingBox().inflate(2.0), target -> target != elephant && target.isAlive())) {
					victim.hurtServer(entry.getValue().level(),
							victim.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FALL), 10.0f);
					Vec3 away = victim.position().subtract(center).multiply(1.0, 0.0, 1.0);
					if (away.lengthSqr() < 0.01) away = new Vec3(1.0, 0.0, 0.0);
					away = away.normalize().scale(2.2);
					victim.setDeltaMovement(away.x, 0.65, away.z);
				}
				elephant.discard();
				iterator.remove();
			}
		}
	}

	static void dismiss(ServerPlayer player, boolean refund) {
		boolean dismissed = false;
		Iterator<Map.Entry<UUID, SummonInfo>> summonIterator = SUMMONS.entrySet().iterator();
		while (summonIterator.hasNext()) {
			SummonInfo summon = summonIterator.next().getValue();
			if (!summon.ownerId().equals(player.getUUID())) continue;
			summon.entity().discard();
			summonIterator.remove();
			dismissed = true;
		}
		NueFlight nue = NUE_FLIGHTS.remove(player.getUUID());
		if (nue != null) { nue.entity().discard(); dismissed = true; }
		RabbitSwarm swarm = RABBIT_SWARMS.remove(player.getUUID());
		if (swarm != null) { swarm.rabbits().forEach(Entity::discard); dismissed = true; }
		DeerRitual deer = DEER_RITUALS.remove(player.getUUID());
		if (deer != null) { deer.deer().discard(); dismissed = true; }
		PullState pull = TOAD_PULLS.remove(player.getUUID());
		if (pull != null) { pull.toad().discard(); dismissed = true; }
		ELEPHANTS.entrySet().removeIf(entry -> {
			if (!entry.getValue().ownerId().equals(player.getUUID())) return false;
			Entity elephant = entry.getValue().level().getEntity(entry.getKey());
			if (elephant != null) elephant.discard();
			return true;
		});
		if (dismissed && refund) {
			int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
			JJK.setCursedEnergy(player, energy + 40, TECHNIQUE.maxCursedEnergy());
			player.sendSystemMessage(Component.literal("Shadow Dismissal restores 40 CE."), true);
		} else if (!dismissed && refund) {
			player.sendSystemMessage(Component.literal("You have no active shikigami to dismiss."), true);
		}
	}

	static void clear(ServerPlayer player) {
		dismiss(player, false);
		NUE_FLIGHTS.remove(player.getUUID());
		RABBIT_SWARMS.remove(player.getUUID());
		DEER_RITUALS.remove(player.getUUID());
		TOAD_PULLS.remove(player.getUUID());
		ELEPHANTS.entrySet().removeIf(entry -> entry.getValue().ownerId().equals(player.getUUID()));
	}

	static void serverStopping() {
		for (SummonInfo summon : SUMMONS.values()) summon.entity().discard();
		SUMMONS.clear();
		NUE_FLIGHTS.values().forEach(flight -> flight.entity().discard());
		RABBIT_SWARMS.values().forEach(swarm -> swarm.rabbits().forEach(Entity::discard));
		DEER_RITUALS.values().forEach(ritual -> ritual.deer().discard());
		TOAD_PULLS.values().forEach(pull -> pull.toad().discard());
		NUE_FLIGHTS.clear();
		RABBIT_SWARMS.clear();
		DEER_RITUALS.clear();
		TOAD_PULLS.clear();
		ELEPHANTS.clear();
	}

	private static List<Mob> summons(ServerPlayer player, String kind) {
		List<Mob> result = new ArrayList<>();
		Iterator<Map.Entry<UUID, SummonInfo>> iterator = SUMMONS.entrySet().iterator();
		while (iterator.hasNext()) {
			SummonInfo summon = iterator.next().getValue();
			if (!summon.entity().isAlive()) {
				iterator.remove();
				continue;
			}
			if (summon.ownerId().equals(player.getUUID()) && summon.level() == player.level()
					&& summon.kind().equals(kind) && summon.entity() instanceof Mob mob) result.add(mob);
		}
		return result;
	}

	private static void tagSummon(Entity entity, ServerPlayer player, String kind) {
		SUMMONS.put(entity.getUUID(), new SummonInfo(player.getUUID(), (ServerLevel) player.level(), entity, kind));
	}

	private static Shikigami selected(ServerPlayer player) {
		String id = player.getAttachedOrCreate(SELECTED_SHIKIGAMI);
		for (Shikigami shikigami : Shikigami.values()) if (shikigami.id.equals(id)) return shikigami;
		return Shikigami.DIVINE_DOGS;
	}

	private static LivingEntity findLookedAt(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(range));
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
				entity -> entity != player && entity.isAlive() && !entity.isAlliedTo(player)
						&& entity.getBoundingBox().inflate(0.2).clip(eye, end).isPresent())
				.stream().min((first, second) -> Double.compare(
						first.getBoundingBox().getCenter().distanceToSqr(eye),
						second.getBoundingBox().getCenter().distanceToSqr(eye))).orElse(null);
	}

	private static boolean isMegumi(ServerPlayer player) {
		return player.isAlive() && TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	enum Shikigami {
		DIVINE_DOGS("divine_dogs", "Divine Dogs", 20, DIVINE_DOGS_COOLDOWN),
		NUE("nue", "Nue", 15, NUE_COOLDOWN),
		TOAD("toad", "Toad", 5, TOAD_COOLDOWN),
		RABBIT_ESCAPE("rabbit_escape", "Rabbit Escape", 5, RABBIT_ESCAPE_COOLDOWN),
		MAX_ELEPHANT("max_elephant", "Max Elephant", 30, MAX_ELEPHANT_COOLDOWN),
		ROUND_DEER("round_deer", "Round Deer", 20, ROUND_DEER_COOLDOWN);

		final String id;
		final String displayName;
		final int cost;
		final int cooldown;

		Shikigami(String id, String displayName, int cost, int cooldown) {
			this.id = id;
			this.displayName = displayName;
			this.cost = cost;
			this.cooldown = cooldown;
		}
	}

	private static final class EntityTypeFactory {
		private EntityTypeFactory() { }
		static Mob createMob(ServerLevel level, String type) {
			var entityType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type));
			if (entityType == null) return null;
			Entity entity = entityType.create(level, EntitySpawnReason.TRIGGERED);
			return entity instanceof Mob mob ? mob : null;
		}
	}

	private record NueFlight(ServerLevel level, Mob entity, Vec3 direction, long expiresAt, Set<UUID> hitEntities) { }
	private record RabbitSwarm(ServerLevel level, LivingEntity target, List<Mob> rabbits, long expiresAt,
			long lastDamageTick) { }
	private record DeerRitual(ServerLevel level, Mob deer, Vec3 center, long expiresAt, long lastEnergyTick) { }
	private record PullState(ServerLevel level, LivingEntity target, Mob toad, long expiresAt) { }
	private record ElephantFall(ServerLevel level, UUID ownerId, long expiresAt) { }
	private record SummonInfo(UUID ownerId, ServerLevel level, Entity entity, String kind) { }
}
