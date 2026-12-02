package com.jjkmod;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Dragon Bone Katana and its stored kinetic energy. */
public final class DragonBoneKatana {
	private static final int MAX_ENERGY = 100;
	private static final ThreadLocal<Boolean> APPLYING_BONUS = ThreadLocal.withInitial(() -> false);
	private static final Set<UUID> RELEASE_ARMED = new HashSet<>();

	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Integer> ENERGY =
			AttachmentRegistry.create(JJK.id("dragon_bone_katana_energy"),
					builder -> builder.persistent(Codec.INT).initializer(() -> 0).copyOnDeath());
	public static final Item ITEM = registerItem();

	private DragonBoneKatana() { }

	public static void register() {
		CreativeModeTab tab = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
				.title(Component.translatable("itemGroup.jjk.main"))
				.icon(() -> new ItemStack(ITEM))
				.displayItems((parameters, entries) -> {
					entries.accept(ITEM);
					entries.accept(TogeInumakiTechnique.THROAT_MEDICINE);
				})
				.alignedRight()
				.build();
		net.minecraft.core.Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, JJK.id("main"), tab);
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).is(ITEM)) {
				return InteractionResult.PASS;
			}
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			if (player instanceof ServerPlayer serverPlayer) armRelease(serverPlayer);
			return InteractionResult.SUCCESS;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register(DragonBoneKatana::afterDamage);
	}

	private static Item registerItem() {
		Identifier id = JJK.id("dragon_bone_katana");
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		var attributes = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
				.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(JJK.id("dragon_bone_katana_damage"),
						7.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.add(Attributes.ATTACK_SPEED, new AttributeModifier(JJK.id("dragon_bone_katana_speed"),
						-2.4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		Item item = new KatanaItem(new Item.Properties().setId(key).durability(1600).attributes(attributes.build())
				.component(DataComponents.LORE, new ItemLore(List.of(
						Component.literal("Stores kinetic energy from combat."),
						Component.literal("Hits dealt: +10%  |  Hits taken: +15%"),
						Component.literal("Right-click to arm a charged release."),
						Component.literal("Energy boosts damage and knockback.")))));
		return net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id, item);
	}

	private static void armRelease(ServerPlayer player) {
		int energy = player.getAttachedOrCreate(ENERGY);
		if (energy <= 0) {
			player.sendSystemMessage(Component.literal("The Dragon Bone Katana has no stored kinetic energy."), true);
			return;
		}
		if (RELEASE_ARMED.add(player.getUUID())) {
			player.sendSystemMessage(Component.literal("Release mode armed. Your next successful hit will unleash "
					+ energy + "% kinetic energy."), true);
		} else {
			RELEASE_ARMED.remove(player.getUUID());
			player.sendSystemMessage(Component.literal("Release mode cancelled."), true);
		}
	}

	private static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage,
			float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0.0f || APPLYING_BONUS.get()) return;

		if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& attacker.getMainHandItem().is(ITEM)) {
			int energy = Math.min(MAX_ENERGY, attacker.getAttachedOrCreate(ENERGY) + 10);
			int passiveBonus = damageBonus(energy);
			boolean releasing = RELEASE_ARMED.remove(attacker.getUUID());
			float releaseBonus = releasing ? energy / 100.0f : 0.0f;
			attacker.setAttached(ENERGY, releasing ? 0 : energy);
			if (passiveBonus > 0 || releasing) {
				applyKineticStrike(attacker, victim, baseDamage,
						1.0f + passiveBonus / 100.0f + releaseBonus,
						passiveBonus + (releasing ? energy : 0));
			}
			String tier = passiveBonus > 0 ? " (+" + passiveBonus + "% power)" : "";
			attacker.sendSystemMessage(Component.literal("Kinetic energy: " + energy + "%" + tier
					+ (releasing ? " — released!" : "")), true);
		}

		if (victim instanceof ServerPlayer defender && source.getEntity() instanceof LivingEntity attacker
				&& source.getDirectEntity() == attacker && defender.getMainHandItem().is(ITEM)) {
			int energy = Math.min(MAX_ENERGY, defender.getAttachedOrCreate(ENERGY) + 15);
			defender.setAttached(ENERGY, energy);
			int passiveBonus = damageBonus(energy);
			defender.sendSystemMessage(Component.literal("Kinetic energy: " + energy + "%"
					+ (passiveBonus > 0 ? " (+" + passiveBonus + "% power)" : "")), true);
		}
	}

	private static int damageBonus(int energy) {
		if (energy >= MAX_ENERGY) return 60;
		if (energy > 75) return 45;
		if (energy > 50) return 30;
		if (energy > 25) return 15;
		return 0;
	}

	private static void applyKineticStrike(ServerPlayer attacker, LivingEntity victim, float baseDamage,
			float damageMultiplier, int knockbackBonusPercent) {
		APPLYING_BONUS.set(true);
		try {
			victim.hurtServer(attacker.level(), attacker.damageSources().playerAttack(attacker),
					baseDamage * damageMultiplier);
			if (knockbackBonusPercent > 0) {
				Vec3 direction = victim.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0).normalize();
				double strength = 0.4 * knockbackBonusPercent / 100.0;
				victim.setDeltaMovement(victim.getDeltaMovement().add(
						direction.x * strength, 0.08 * strength, direction.z * strength));
				if (victim instanceof ServerPlayer target) {
					target.connection.send(new ClientboundSetEntityMotionPacket(target));
				}
			}
		} finally {
			APPLYING_BONUS.set(false);
		}
	}

	public static void clear(ServerPlayer player) {
		RELEASE_ARMED.remove(player.getUUID());
	}

	private static final class KatanaItem extends Item {
		private KatanaItem(Properties properties) { super(properties); }

		@Override
		public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			if (attacker instanceof ServerPlayer player) stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
	}
}
