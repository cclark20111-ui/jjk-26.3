package com.jjkmod;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TogeInumakiTechnique {
	private static final int MAX_SORENESS = 100;
	private static final int SORENESS_PER_ABILITY = 25;
	private static final int CRUSH_COOLDOWN_TICKS = 300;
	private static final int SLEEP_DURATION_TICKS = 200;
	private static final int FALL_BOOST_DURATION_TICKS = 400;
	private static final int MEDICINE_USES = 16;
	private static final double TARGET_RANGE = 24.0;
	private static final double CRATER_RADIUS = 1.0;
	private static final Map<UUID, Integer> SORENESS = new HashMap<>();
	private static final Map<UUID, Long> FALL_BOOSTED = new HashMap<>();
	private static final Map<UUID, Long> SLEEPING_TARGETS = new HashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_FALL_BOOST = ThreadLocal.withInitial(() -> false);

	public static final Item THROAT_MEDICINE = registerMedicine();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("toge_inumaki"), Component.literal("Toge Inumaki"),
			Component.literal("Cursed speech commands opponents at the cost of throat soreness."),
			Component.literal("60 CE. Throat Soreness increases by 25% per ability use: at 25%, the next use deals 1 self-damage; at 50%, it costs 5 extra CE; at 75%, it deals 2 self-damage and costs 10 extra CE; at 100%, the next use is canceled, costs 10 CE, and deals 3 self-damage. A Bottle of Throat Medicine has 16 uses, does not stack, and reduces soreness by 50%. Restricted Speech deals 2 damage to you when targeting someone with equal CE; targeting someone with more CE deals 3 damage to you and has a 35% chance to fail. Get Crushed/Fall deals 6 damage and makes a small crater, or forces an airborne target down with 10% extra fall damage and speed. Sleep applies Slowness V, Blindness, and Darkness for 10 seconds or until the target is damaged."),
			60,
			List.of(
					new Ability(JJK.id("get_crushed_fall"), Component.literal("Get Crushed / Fall"),
							Component.literal("Command a target in sight within 24 blocks to the ground. Grounded targets take 6 damage and a small crater forms; airborne targets are driven down with 10% extra fall damage and speed. Costs 30 CE; 15-second cooldown."),
							Items.ANVIL, 30, CRUSH_COOLDOWN_TICKS,
							player -> findTarget(player) != null,
							Component.literal("Look at a living target within 24 blocks."),
							TogeInumakiTechnique::getCrushed, TechniqueVfx::inumakiCommand, null),
					new Ability(JJK.id("inumaki_sleep"), Component.literal("Sleep"),
							Component.literal("Command a target in sight within 24 blocks to sleep: Slowness V, Blindness, and Darkness for 10 seconds, ending early if damaged. Costs 20 CE; no cooldown."),
							Items.PHANTOM_MEMBRANE, 20, 0,
							player -> findTarget(player) != null,
							Component.literal("Look at a living target within 24 blocks."),
							TogeInumakiTechnique::sleep, TechniqueVfx::inumakiCommand, null)),
			player -> { });

	private TogeInumakiTechnique() { }

	public static void register() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!stack.is(THROAT_MEDICINE)) return InteractionResult.PASS;
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			if (player instanceof ServerPlayer serverPlayer) {
				drinkMedicine(serverPlayer, hand);
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}

	private static Item registerMedicine() {
		Identifier id = JJK.id("bottle_of_throat_medicine");
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		return net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id,
				new Item(new Item.Properties().setId(key).stacksTo(1).durability(MEDICINE_USES)
						.component(DataComponents.ITEM_MODEL, JJK.id("throat_medicine"))
						.component(DataComponents.CUSTOM_NAME, Component.literal("Bottle of Throat Medicine"))
						.component(DataComponents.LORE, new ItemLore(List.of(
								Component.literal("16 uses; does not stack."),
								Component.literal("Reduces Toge Inumaki's throat soreness by 50%."))))));
	}

	private static void drinkMedicine(ServerPlayer player, InteractionHand hand) {
		if (!isInumaki(player)) {
			player.sendSystemMessage(Component.literal("Only Toge Inumaki can use throat medicine."), true);
			return;
		}
		int current = SORENESS.getOrDefault(player.getUUID(), 0);
		int reduced = Math.max(0, current - 50);
		SORENESS.put(player.getUUID(), reduced);
		ItemStack medicine = player.getItemInHand(hand);
		medicine.hurtAndBreak(1, player,
				hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
		player.sendSystemMessage(Component.literal("Throat soreness reduced to " + reduced + "%."), true);
	}

	static boolean checkAbilityUse(ServerPlayer player, int currentEnergy, int abilityCost) {
		if (!isInumaki(player)) return true;
		int soreness = SORENESS.getOrDefault(player.getUUID(), 0);
		if (soreness >= MAX_SORENESS) {
			JJK.setCursedEnergy(player, Math.max(0, currentEnergy - 10), TECHNIQUE.maxCursedEnergy());
			player.hurtServer((ServerLevel) player.level(), player.damageSources().magic(), 3.0f);
			player.sendSystemMessage(Component.literal("Your throat is too sore! The command fails."), true);
			return false;
		}

		int surcharge = soreness >= 75 ? 10 : soreness >= 50 ? 5 : 0;
		if (currentEnergy < abilityCost + surcharge) {
			player.sendSystemMessage(Component.literal("Not enough CE: throat soreness adds "
					+ surcharge + " CE to this ability."), true);
			return false;
		}
		return true;
	}

	static int abilitySurcharge(ServerPlayer player) {
		if (!isInumaki(player)) return 0;
		int soreness = SORENESS.getOrDefault(player.getUUID(), 0);
		return soreness >= 75 ? 10 : soreness >= 50 ? 5 : 0;
	}

	static void onAbilityUsed(ServerPlayer player) {
		if (!isInumaki(player)) return;
		int current = SORENESS.getOrDefault(player.getUUID(), 0);
		if (current == 25) applySelfDamage(player, 1.0f);
		else if (current == 75) applySelfDamage(player, 2.0f);
		int soreness = Math.min(MAX_SORENESS, current + SORENESS_PER_ABILITY);
		SORENESS.put(player.getUUID(), soreness);
		player.sendSystemMessage(Component.literal("Throat soreness: " + soreness + "%."), true);
	}

	private static LivingEntity findTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(TARGET_RANGE));
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(TARGET_RANGE),
				entity -> entity != player && entity.isAlive()
						&& player.hasLineOfSight(entity)
						&& entity.getBoundingBox().inflate(0.2).clip(eye, end).isPresent())
				.stream().min((first, second) -> Double.compare(
						first.getBoundingBox().getCenter().distanceToSqr(eye),
						second.getBoundingBox().getCenter().distanceToSqr(eye))).orElse(null);
	}

	private static void getCrushed(ServerPlayer player) {
		LivingEntity target = findTarget(player);
		if (target == null || !speechAffectsTarget(player, target)) return;
		if (target.isFallFlying() || !target.onGround()) {
			FALL_BOOSTED.put(target.getUUID(),
					(long) player.level().getServer().getTickCount() + FALL_BOOST_DURATION_TICKS);
			Vec3 velocity = target.getDeltaMovement();
			target.setDeltaMovement(velocity.x,
					velocity.y < 0.0 ? velocity.y * 1.1 : -0.75, velocity.z);
			target.fallDistance = Math.max(target.fallDistance, 1.0f) * 1.1f;
			if (target instanceof ServerPlayer targetPlayer) {
				targetPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(targetPlayer));
			}
			player.sendSystemMessage(Component.literal("Fall!"), true);
			return;
		}

		target.hurtServer((ServerLevel) target.level(), player.damageSources().magic(), 6.0f);
		createCrater((ServerLevel) target.level(), target.position());
		TechniqueVfx.inumakiImpact((ServerLevel) target.level(), target.position());
	}

	private static void sleep(ServerPlayer player) {
		LivingEntity target = findTarget(player);
		if (target == null || !speechAffectsTarget(player, target)) return;
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SLEEP_DURATION_TICKS, 4, true, true, true));
		target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SLEEP_DURATION_TICKS, 0, true, true, true));
		target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, SLEEP_DURATION_TICKS, 0, true, true, true));
		SLEEPING_TARGETS.put(target.getUUID(),
				(long) player.level().getServer().getTickCount() + SLEEP_DURATION_TICKS);
	}

	private static boolean speechAffectsTarget(ServerPlayer user, LivingEntity target) {
		if (!(target instanceof ServerPlayer targetPlayer)) return true;
		int userEnergy = Math.max(0, user.getAttachedOrCreate(JJK.CURSED_ENERGY));
		int targetEnergy = Math.max(0, targetPlayer.getAttachedOrCreate(JJK.CURSED_ENERGY));
		if (targetEnergy == userEnergy) {
			applySelfDamage(user, 2.0f);
			return true;
		}
		if (targetEnergy > userEnergy) {
			applySelfDamage(user, 3.0f);
			if (user.getRandom().nextFloat() < 0.35f) {
				user.sendSystemMessage(Component.literal("Your command failed against their stronger cursed energy."), true);
				return false;
			}
		}
		return true;
	}

	private static void applySelfDamage(ServerPlayer player, float amount) {
		player.hurtServer((ServerLevel) player.level(), player.damageSources().magic(), amount);
	}

	private static void createCrater(ServerLevel level, Vec3 center) {
		int baseX = net.minecraft.core.BlockPos.containing(center).getX();
		int baseY = net.minecraft.core.BlockPos.containing(center).getY() - 1;
		int baseZ = net.minecraft.core.BlockPos.containing(center).getZ();
		for (int x = baseX - 1; x <= baseX + 1; x++) {
			for (int z = baseZ - 1; z <= baseZ + 1; z++) {
				double distance = Math.sqrt((x + 0.5 - center.x) * (x + 0.5 - center.x)
						+ (z + 0.5 - center.z) * (z + 0.5 - center.z));
				if (distance > CRATER_RADIUS) continue;
				net.minecraft.core.BlockPos position = new net.minecraft.core.BlockPos(x, baseY, z);
				BlockState state = level.getBlockState(position);
				if (state.isAir() || state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, position) < 0.0f) continue;
				level.destroyBlock(position, false);
			}
		}
	}

	static void afterDeath(LivingEntity victim, DamageSource source) {
		FALL_BOOSTED.remove(victim.getUUID());
		SLEEPING_TARGETS.remove(victim.getUUID());
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (APPLYING_FALL_BOOST.get()) return true;
		Long expiresAt = FALL_BOOSTED.get(victim.getUUID());
		if (expiresAt == null || amount <= 0.0f || !source.is(DamageTypeTags.IS_FALL)) return true;
		APPLYING_FALL_BOOST.set(true);
		boolean successful;
		try {
			successful = victim.hurtServer((ServerLevel) victim.level(), source, amount * 1.1f);
		} finally {
			APPLYING_FALL_BOOST.set(false);
		}
		if (successful) {
			FALL_BOOSTED.remove(victim.getUUID());
			createCrater((ServerLevel) victim.level(), victim.position());
			TechniqueVfx.inumakiImpact((ServerLevel) victim.level(), victim.position());
		}
		return false;
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (damageTaken <= 0.0f || blocked) return;
		Long sleepExpiry = SLEEPING_TARGETS.remove(victim.getUUID());
		if (sleepExpiry != null) {
			victim.removeEffect(MobEffects.SLOWNESS);
			victim.removeEffect(MobEffects.BLINDNESS);
			victim.removeEffect(MobEffects.DARKNESS);
		}
	}

	static void tickServer(MinecraftServer server, long tick) {
		FALL_BOOSTED.entrySet().removeIf(entry -> tick >= entry.getValue()
				|| findLivingEntity(server, entry.getKey()) == null);
		SLEEPING_TARGETS.entrySet().removeIf(entry -> {
			LivingEntity target = findLivingEntity(server, entry.getKey());
			if (tick < entry.getValue() && target != null) return false;
			if (target != null) {
				target.removeEffect(MobEffects.SLOWNESS);
				target.removeEffect(MobEffects.BLINDNESS);
				target.removeEffect(MobEffects.DARKNESS);
			}
			return true;
		});
	}

	private static LivingEntity findLivingEntity(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			LivingEntity entity = level.getEntity(id) instanceof LivingEntity living ? living : null;
			if (entity != null) return entity;
		}
		return null;
	}

	static void clear(ServerPlayer player) {
		UUID id = player.getUUID();
		SORENESS.remove(id);
		FALL_BOOSTED.remove(id);
		SLEEPING_TARGETS.remove(id);
	}

	private static boolean isInumaki(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}
}
