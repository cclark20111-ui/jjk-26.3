package com.jjkmod;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public final class TojiFushiguroTechnique {
	private static final int FLASH_STEP_COOLDOWN_TICKS = 160;
	private static final int LIMIT_BREAKER_COOLDOWN_TICKS = 1200;
	private static final int LIMIT_BREAKER_DURATION_TICKS = 400;
	private static final double FLASH_STEP_DISTANCE = 8.0;
	private static final Identifier SPEED_MODIFIER_ID = JJK.id("toji_heavenly_speed");
	private static final Identifier LIMIT_SPEED_MODIFIER_ID = JJK.id("toji_limit_breaker_speed");
	private static final AttributeModifier SPEED_MODIFIER =
			new AttributeModifier(SPEED_MODIFIER_ID, 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	private static final AttributeModifier LIMIT_SPEED_MODIFIER =
			new AttributeModifier(LIMIT_SPEED_MODIFIER_ID, 0.45, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<List<ItemStack>> CURSE_INVENTORY =
			AttachmentRegistry.create(JJK.id("toji_inventory_curse"),
					builder -> builder.persistent(ItemStack.CODEC.listOf()).initializer(TojiFushiguroTechnique::emptyInventory)
							.copyOnDeath());
	private static final Map<UUID, Long> LIMIT_BREAKER_ENDS = new HashMap<>();
	private static final Map<UUID, Afterimage> AFTERIMAGES = new HashMap<>();
	private static final Map<Mob, PerceptionState> IMPAIRED_PERCEPTION = new WeakHashMap<>();
	private static final ThreadLocal<LivingEntity> APPLYING_DAMAGE_BONUS = new ThreadLocal<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("toji_fushiguro"), Component.literal("Toji Fushiguro"),
			Component.literal("Heavenly speed, an inventory curse, and devastating close-range bursts."),
			Component.literal("Heavenly Speed increases movement speed by 25%. Impaired Perception gives nearby hostile mobs a 40% chance to lose their target. Inventory Curse stores eight items, slowly repairs their durability, and on death retains slots 1-2 plus two randomly selected slots; empty slots can be selected. Flash Step requires forward movement and teleports eight blocks ahead. Limit Breaker boosts damage by 25% and movement by 45%, and grants invisibility for 20 seconds."),
			0,
			List.of(
					new Ability(JJK.id("flash_step"), Component.literal("Flash Step"),
							Component.literal("While moving forward, teleport eight blocks ahead and leave brief afterimages. No CE; 8-second cooldown."),
							Items.ENDER_PEARL, 0, FLASH_STEP_COOLDOWN_TICKS,
							TojiFushiguroTechnique::canFlashStep,
							Component.literal("Move forward and ensure there is room eight blocks ahead."),
							TojiFushiguroTechnique::flashStep, TechniqueVfx::tojiFlashStep, null),
					new Ability(JJK.id("limit_breaker"), Component.literal("Limit Breaker"),
							Component.literal("For 20 seconds, increase damage by 25%, movement speed by 45%, and become invisible. No CE; 60-second cooldown."),
							Items.NETHERITE_INGOT, 0, LIMIT_BREAKER_COOLDOWN_TICKS,
							player -> true, Component.empty(),
							TojiFushiguroTechnique::limitBreaker, TechniqueVfx::tojiLimitBreaker, null)),
			TojiFushiguroTechnique::tickPassive);

	private TojiFushiguroTechnique() { }

	public static void register() {
		UseItemCallback.EVENT.register(TojiFushiguroTechnique::openWithEmptyHand);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> openWithEmptyHand(player, level, hand));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> openWithEmptyHand(player, level, hand));
		ServerLivingEntityEvents.AFTER_DEATH.register(TojiFushiguroTechnique::afterDeath);
	}

	private static net.minecraft.world.InteractionResult openWithEmptyHand(
			Player player, net.minecraft.world.level.Level level, net.minecraft.world.InteractionHand hand) {
		if (hand != net.minecraft.world.InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()
				|| player.isSpectator()) return net.minecraft.world.InteractionResult.PASS;
		if (level.isClientSide()) {
			return AbilityHotbarHud.isTojiTechnique()
					? net.minecraft.world.InteractionResult.SUCCESS : net.minecraft.world.InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer serverPlayer && isToji(serverPlayer)) {
			openInventoryCurse(serverPlayer);
			return net.minecraft.world.InteractionResult.SUCCESS;
		}
		return net.minecraft.world.InteractionResult.PASS;
	}

	private static void tickPassive(ServerPlayer player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null && !speed.hasModifier(SPEED_MODIFIER_ID)) speed.addTransientModifier(SPEED_MODIFIER);

		long tick = player.level().getServer().getTickCount();
		if (tick % 10L == 0L) TechniqueVfx.tojiCurseWrap(player, tick);
		long limitBreakerEnd = LIMIT_BREAKER_ENDS.getOrDefault(player.getUUID(), 0L);
		if (tick >= limitBreakerEnd) {
			LIMIT_BREAKER_ENDS.remove(player.getUUID());
			if (speed != null) speed.removeModifier(LIMIT_SPEED_MODIFIER_ID);
		} else if (speed != null && !speed.hasModifier(LIMIT_SPEED_MODIFIER_ID)) {
			speed.addTransientModifier(LIMIT_SPEED_MODIFIER);
		}

		AABB area = player.getBoundingBox().inflate(32.0);
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area,
				candidate -> candidate instanceof Enemy && candidate.isAlive())) {
			PerceptionState previous = IMPAIRED_PERCEPTION.get(mob);
			if (previous != null && previous.hiddenUntil() > tick) {
				if (mob.getTarget() != null) mob.setTarget(null);
				continue;
			}
			if (mob.getTarget() != player) continue;
			if (previous != null && tick - previous.lastRoll() < 40L) continue;

			if (player.getRandom().nextFloat() < 0.4f) {
				IMPAIRED_PERCEPTION.put(mob, new PerceptionState(tick, tick + 40L));
				mob.setTarget(null);
			} else {
				IMPAIRED_PERCEPTION.put(mob, new PerceptionState(tick, 0L));
			}
		}

		if (tick % 200L == 0L) repairCurseInventory(player);
	}

	private static boolean canFlashStep(ServerPlayer player) {
		if (!isMovingForward(player)) return false;
		Vec3 destination = flashStepDestination(player);
		if (destination == null || !player.level().noCollision(player,
				player.getBoundingBox().move(destination.subtract(player.position())))) return false;
		Vec3 eyeOffset = new Vec3(0.0, player.getEyeHeight(), 0.0);
		BlockHitResult obstruction = player.level().clip(new ClipContext(
				player.position().add(eyeOffset), destination.add(eyeOffset),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return obstruction.getType() == BlockHitResult.Type.MISS;
	}

	private static void flashStep(ServerPlayer player) {
		if (!canFlashStep(player)) return;
		Vec3 start = player.position();
		Vec3 destination = flashStepDestination(player);
		if (destination == null) return;
		player.teleportTo(destination.x, destination.y, destination.z);
		AFTERIMAGES.put(player.getUUID(), new Afterimage(start, destination,
				player.level().getServer().getTickCount() + 4L));
		player.sendSystemMessage(Component.literal("Flash Step!"), true);
	}

	private static Vec3 flashStepDestination(ServerPlayer player) {
		Vec3 forward = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
		if (forward.lengthSqr() < 0.001) return null;
		return player.position().add(forward.normalize().scale(FLASH_STEP_DISTANCE));
	}

	private static boolean isMovingForward(ServerPlayer player) {
		var input = player.getLastClientInput();
		return input != null && input.forward();
	}

	private static void limitBreaker(ServerPlayer player) {
		LIMIT_BREAKER_ENDS.put(player.getUUID(),
				(long) player.level().getServer().getTickCount() + LIMIT_BREAKER_DURATION_TICKS);
		player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, LIMIT_BREAKER_DURATION_TICKS,
				0, true, false, false));
		player.sendSystemMessage(Component.literal("Limit Breaker active for 20 seconds."), true);
	}

	static void tickServer(MinecraftServer server, long tick) {
		for (var entry : new ArrayList<>(AFTERIMAGES.entrySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			Afterimage afterimage = entry.getValue();
			if (player == null || !player.isAlive() || !isToji(player) || tick >= afterimage.expiresAt()) {
				AFTERIMAGES.remove(entry.getKey());
				continue;
			}
			TechniqueVfx.tojiAfterimage((ServerLevel) player.level(), afterimage.start(), afterimage.end(), tick);
		}
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0.0f || APPLYING_DAMAGE_BONUS.get() == victim
				|| !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isToji(attacker)) return true;

		double multiplier = LIMIT_BREAKER_ENDS.getOrDefault(attacker.getUUID(), 0L)
				> attacker.level().getServer().getTickCount() ? 1.25 : 1.0;
		if (multiplier == 1.0) return true;

		APPLYING_DAMAGE_BONUS.set(victim);
		try {
			victim.hurtServer((ServerLevel) victim.level(), source, (float) (amount * multiplier));
		} finally {
			APPLYING_DAMAGE_BONUS.remove();
		}
		return false;
	}

	private static void openInventoryCurse(ServerPlayer player) {
		SimpleContainer container = new SimpleContainer(9);
		List<ItemStack> contents = player.getAttachedOrCreate(CURSE_INVENTORY);
		for (int slot = 0; slot < 8; slot++) {
			container.setItem(slot, slot < contents.size() ? contents.get(slot).copy() : ItemStack.EMPTY);
		}
		ItemStack sealed = new ItemStack(Items.BARRIER);
		sealed.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Sealed"));
		sealed.set(net.minecraft.core.component.DataComponents.LORE,
				new ItemLore(List.of(Component.literal("The inventory curse has eight slots."))));
		container.setItem(8, sealed);
		player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
				new InventoryCurseMenu(id, inventory, container, player),
				Component.literal("Inventory Curse")));
	}

	private static List<ItemStack> emptyInventory() {
		List<ItemStack> inventory = new ArrayList<>(8);
		for (int slot = 0; slot < 8; slot++) inventory.add(ItemStack.EMPTY);
		return inventory;
	}

	private static void repairCurseInventory(ServerPlayer player) {
		List<ItemStack> stored = player.getAttachedOrCreate(CURSE_INVENTORY);
		List<ItemStack> repaired = new ArrayList<>(8);
		boolean changed = false;
		for (int slot = 0; slot < 8; slot++) {
			ItemStack stack = slot < stored.size() ? stored.get(slot).copy() : ItemStack.EMPTY;
			if (stack.isDamageableItem() && stack.getDamageValue() > 0) {
				stack.setDamageValue(stack.getDamageValue() - 1);
				changed = true;
			}
			repaired.add(stack);
		}
		if (changed || stored.size() != 8) player.setAttached(CURSE_INVENTORY, repaired);
	}

	private static void afterDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof ServerPlayer player) || !isToji(player)
				|| player.level().getGameRules().get(
						net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY)) return;

		List<ItemStack> stored = player.getAttachedOrCreate(CURSE_INVENTORY);
		List<ItemStack> retained = new ArrayList<>(8);
		Set<Integer> preservedSlots = new HashSet<>(Set.of(0, 1));
		List<Integer> optionalSlots = new ArrayList<>(List.of(2, 3, 4, 5, 6, 7));
		for (int selection = 0; selection < 2; selection++) {
			preservedSlots.add(optionalSlots.remove(player.getRandom().nextInt(optionalSlots.size())));
		}

		for (int slot = 0; slot < 8; slot++) {
			ItemStack stack = slot < stored.size() ? stored.get(slot).copy() : ItemStack.EMPTY;
			if (preservedSlots.contains(slot)) {
				retained.add(stack);
			} else {
				retained.add(ItemStack.EMPTY);
				if (!stack.isEmpty()) {
					net.minecraft.world.entity.item.ItemEntity item =
							new net.minecraft.world.entity.item.ItemEntity(
									player.level(), player.getX(), player.getY(), player.getZ(), stack);
					player.level().addFreshEntity(item);
				}
			}
		}
		player.setAttached(CURSE_INVENTORY, retained);
	}

	private static boolean isToji(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	static void clear(ServerPlayer player) {
		LIMIT_BREAKER_ENDS.remove(player.getUUID());
		AFTERIMAGES.remove(player.getUUID());
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(SPEED_MODIFIER_ID);
			speed.removeModifier(LIMIT_SPEED_MODIFIER_ID);
		}
	}

	private record PerceptionState(long lastRoll, long hiddenUntil) { }
	private record Afterimage(Vec3 start, Vec3 end, long expiresAt) { }

	private static final class InventoryCurseMenu extends ChestMenu {
		private final ServerPlayer owner;
		private final SimpleContainer container;

		private InventoryCurseMenu(int id, Inventory inventory, SimpleContainer container, ServerPlayer owner) {
			super(MenuType.GENERIC_9x1, id, inventory, container, 1);
			this.container = container;
			this.owner = owner;
		}

		@Override
		public void clicked(int slot, int button, ContainerInput input, Player player) {
			if (slot == 8) return;
			super.clicked(slot, button, input, player);
		}

		@Override
		public boolean canDragTo(net.minecraft.world.inventory.Slot slot) {
			return (slot.container != container || slot.index < 8) && super.canDragTo(slot);
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public void removed(Player player) {
			super.removed(player);
			List<ItemStack> contents = new ArrayList<>(8);
			for (int slot = 0; slot < 8; slot++) contents.add(container.getItem(slot).copy());
			owner.setAttached(CURSE_INVENTORY, contents);
		}
	}
}
