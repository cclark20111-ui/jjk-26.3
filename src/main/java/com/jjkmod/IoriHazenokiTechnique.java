package com.jjkmod;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class IoriHazenokiTechnique {
	private static final double SUICIDE_RADIUS = 7.0;
	private static final Map<UUID, SuicideCharge> SUICIDE_CHARGES = new HashMap<>();
	private static final Map<UUID, ThrownSnowball> THROWN_SNOWBALLS = new HashMap<>();
	private static final Map<UUID, DamageCapture> BLAST_DAMAGE = new HashMap<>();
	private static final String HAZENOKI_SNOWBALL_TAG = "jjk_hazenoki_snowball";
	private static final net.minecraft.resources.Identifier HAZENOKI_SNOWBALL_MODEL = JJK.id("hazenoki_snowball");

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("iori_hazenoki"), Component.literal("Iori Hazenoki"),
			Component.literal("An explosive technique with blast resistance and powerful area attacks."),
			Component.literal("60 CE. Passives: 85% resistance to explosive damage and 10% increased knockback dealt."),
			60,
			List.of(
					new Ability(JJK.id("bodily_detonation"), Component.literal("Bodily Detonation"),
							Component.literal("Take 3 damage to receive a custom snowball. Throw it at a target for 7 damage and 20% knockback. Costs 10 CE; 4 second cooldown."),
							Items.SNOWBALL, 10, 80, player -> true, Component.empty(),
							IoriHazenokiTechnique::prepareSnowball, TechniqueVfx::hazenokiSnowballCreated, null),
					new Ability(JJK.id("explosive_suicide"), Component.literal("Explosive Suicide"),
							Component.literal("Create a 7-block radius and apply Slowness III to those inside. After 5 seconds, explode for 15 damage to everyone in the area and yourself. Then gain Regeneration I and Absorption I. Costs 60 CE."),
							Items.TNT, 60, 0, player -> !SUICIDE_CHARGES.containsKey(player.getUUID()), Component.empty(),
							IoriHazenokiTechnique::startSuicideCharge, TechniqueVfx::explosiveCharge, null)),
			IoriHazenokiTechnique::applyPassive);

	private IoriHazenokiTechnique() { }

	public static void register() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack held = player.getItemInHand(hand);
			if (!isHazenokiSnowball(held)) return InteractionResult.PASS;
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			if (player instanceof ServerPlayer serverPlayer) {
				if (!isIori(serverPlayer) || JJK.isTechniqueDisabled(serverPlayer)) {
					serverPlayer.sendSystemMessage(Component.literal("This cursed snowball can only be used by an active Iori Hazenoki."), true);
					return InteractionResult.SUCCESS;
				}
				throwSnowball(serverPlayer, hand);
			}
			return InteractionResult.SUCCESS;
		});
	}

	private static void applyPassive(ServerPlayer player) {
		tickSuicideCharge(player);
	}

	private static void prepareSnowball(ServerPlayer player) {
		ItemStack snowball = new ItemStack(Items.SNOWBALL);
		snowball.set(DataComponents.CUSTOM_NAME, Component.literal("Hazenoki's Explosive Snowball"));
		snowball.set(DataComponents.ITEM_MODEL, HAZENOKI_SNOWBALL_MODEL);
		CompoundTag marker = new CompoundTag();
		marker.putString(HAZENOKI_SNOWBALL_TAG, "true");
		snowball.set(DataComponents.CUSTOM_DATA, CustomData.of(marker));
		if (!player.addItem(snowball)) {
			ServerLevel level = player.level();
			level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), snowball));
		}
		float remainingHealth = player.getHealth() - 3.0f;
		player.setHealth(Math.max(0.0f, remainingHealth));
		if (remainingHealth <= 0.0f) player.die(player.damageSources().magic());
		player.sendSystemMessage(Component.literal("You formed an explosive snowball. Throw it at a target."), true);
	}

	private static boolean isHazenokiSnowball(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return stack.is(Items.SNOWBALL) && HAZENOKI_SNOWBALL_MODEL.equals(stack.get(DataComponents.ITEM_MODEL))
				&& data != null && "true".equals(data.copyTag().getStringOr(HAZENOKI_SNOWBALL_TAG, ""));
	}

	private static void throwSnowball(ServerPlayer player, net.minecraft.world.InteractionHand hand) {
		if (THROWN_SNOWBALLS.containsKey(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Your explosive snowball is already in flight."), true);
			return;
		}
		ItemStack held = player.getItemInHand(hand);
		if (!isHazenokiSnowball(held)) return;
		ItemStack thrownStack = held.copyWithCount(1);
		held.shrink(1);

		ServerLevel level = player.level();
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition().add(direction.scale(0.6));
		ItemEntity projectile = new ItemEntity(level, origin.x, origin.y, origin.z, thrownStack);
		projectile.setNoGravity(true);
		projectile.setNeverPickUp();
		projectile.setDeltaMovement(direction.scale(0.9));
		level.addFreshEntity(projectile);
		long expiresAt = level.getServer().getTickCount() + 100L;
		THROWN_SNOWBALLS.put(player.getUUID(), new ThrownSnowball(level, projectile, origin, expiresAt));
	}

	static void tickThrownSnowballs(net.minecraft.server.MinecraftServer server) {
		var iterator = THROWN_SNOWBALLS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			ThrownSnowball state = entry.getValue();
			if (owner == null || !owner.isAlive() || owner.level() != state.level()
					|| !state.projectile().isAlive() || server.getTickCount() >= state.expiresAt()
					|| state.projectile().position().distanceToSqr(state.origin()) > 1024.0) {
				state.projectile().discard();
				iterator.remove();
				continue;
			}

			Vec3 position = state.projectile().position();
			LivingEntity target = state.level().getEntitiesOfClass(LivingEntity.class,
					state.projectile().getBoundingBox().inflate(0.75),
					candidate -> candidate != owner && candidate.isAlive()
							&& candidate.getBoundingBox().distanceToSqr(position) <= 0.64)
					.stream().min((first, second) -> Double.compare(
							first.getBoundingBox().distanceToSqr(position),
							second.getBoundingBox().distanceToSqr(position))).orElse(null);
			if (target != null) {
				if (target.hurtServer(state.level(), owner.damageSources().playerAttack(owner), 7.0f)) {
					Vec3 velocity = target.getDeltaMovement();
					Vec3 away = target.position().subtract(owner.position()).multiply(1.0, 0.0, 1.0).normalize();
					target.setDeltaMovement(velocity.scale(1.2).add(away.x * 0.08, 0.016, away.z * 0.08));
					if (target instanceof ServerPlayer hitPlayer) {
						hitPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(hitPlayer));
					}
				}
				TechniqueVfx.explosiveDetonation(state.level(), position);
				state.projectile().discard();
				iterator.remove();
			}
		}
	}

	private static void startSuicideCharge(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		long detonateAt = level.getServer().getTickCount() + 100L;
		SUICIDE_CHARGES.put(player.getUUID(), new SuicideCharge(level, center, detonateAt));
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				player.getBoundingBox().inflate(SUICIDE_RADIUS),
				entity -> entity != player && entity.isAlive()
						&& entity.distanceToSqr(center) <= SUICIDE_RADIUS * SUICIDE_RADIUS)) {
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2, true, false, false));
		}
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2, true, false, false));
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
		DamageSource explosion = player.damageSources().playerAttack(player);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				new net.minecraft.world.phys.AABB(charge.center(), charge.center()).inflate(SUICIDE_RADIUS),
				entity -> entity != player && entity.isAlive()
						&& entity.distanceToSqr(charge.center()) <= SUICIDE_RADIUS * SUICIDE_RADIUS)) {
			target.hurtServer(level, explosion, 15.0f);
		}
		if (player.isAlive()) player.hurtServer(level, player.damageSources().magic(), 15.0f);
		if (player.isAlive()) {
			player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, true, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 0, true, false, false));
		}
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
		ThrownSnowball thrown = THROWN_SNOWBALLS.remove(player.getUUID());
		if (thrown != null) thrown.projectile().discard();
	}

	private static boolean isIori(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private record SuicideCharge(ServerLevel level, Vec3 center, long detonateAt) { }
	private record ThrownSnowball(ServerLevel level, ItemEntity projectile, Vec3 origin, long expiresAt) { }
	private record DamageCapture(DamageSource source, float healthBefore) { }
}
