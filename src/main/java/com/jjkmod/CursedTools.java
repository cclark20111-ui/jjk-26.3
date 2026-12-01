package com.jjkmod;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Cursed tools, their combat attributes, and their R-key abilities. */
public final class CursedTools {
	public static final CustomPacketPayload.Type<ToolAbilityPayload> TOOL_ABILITY_TYPE =
			new CustomPacketPayload.Type<>(JJK.id("tool_ability"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ToolAbilityPayload> TOOL_ABILITY_CODEC =
			StreamCodec.of((buf, payload) -> { }, buf -> new ToolAbilityPayload());

	public static final Item PLAYFUL_CLOUD = register("playful_cloud", 9.0, 0.9, 1800, 3.0);
	public static final Item SPLIT_SOUL_KATANA = register("split_soul_katana", 8.0, 1.6, 1400, 3.0);
	public static final Item INVERTED_SPEAR_OF_HEAVEN = register("inverted_spear_of_heaven", 7.0, 1.2, 1200, 4.0);
	public static final Item DRAGON_BONE = register("dragon_bone", 8.0, 1.0, 1600, 3.0);
	public static final Item CHAIN_OF_A_THOUSAND_MILES = register("chain_of_a_thousand_miles", 5.0, 1.4, 2000, 6.0);

	private static final String[] TOOL_IDS = {
			"playful_cloud", "split_soul_katana", "inverted_spear_of_heaven", "dragon_bone", "chain_of_a_thousand_miles"
	};
	private static final Map<UUID, Map<String, Long>> PLAYER_COOLDOWNS = new HashMap<>();
	private static final Map<UUID, ArmedHit> ARMED_HITS = new HashMap<>();
	private static final Map<UUID, Float> KINETIC_STORAGE = new HashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_KINETIC_STRIKE = ThreadLocal.withInitial(() -> false);
	private static final int ARM_TICKS = 200;
	private static final float MAX_KINETIC_STORAGE = 40.0f;

	private CursedTools() { }

	public static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries -> {
			entries.accept(PLAYFUL_CLOUD);
			entries.accept(SPLIT_SOUL_KATANA);
			entries.accept(INVERTED_SPEAR_OF_HEAVEN);
			entries.accept(DRAGON_BONE);
			entries.accept(CHAIN_OF_A_THOUSAND_MILES);
		});
	}

	private static Item register(String path, double attackDamage, double attackSpeed, int durability, double reach) {
		Identifier id = JJK.id(path);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		ItemAttributeModifiers.Builder attributes = ItemAttributeModifiers.builder()
				.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(JJK.id(path + "_damage"), attackDamage - 1.0,
						AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
				.add(Attributes.ATTACK_SPEED, new AttributeModifier(JJK.id(path + "_speed"), attackSpeed - 4.0,
						AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		if (reach > 3.0) {
			attributes.add(Attributes.ENTITY_INTERACTION_RANGE,
					new AttributeModifier(JJK.id(path + "_reach"), reach - 3.0,
							AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		}
		Item item = new CursedToolItem(new Item.Properties().setId(key).durability(durability)
				.attributes(attributes.build()));
		return net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id, item);
	}

	public static boolean isCursedTool(ItemStack stack) {
		Item item = stack.getItem();
		return item == PLAYFUL_CLOUD || item == SPLIT_SOUL_KATANA || item == INVERTED_SPEAR_OF_HEAVEN
				|| item == DRAGON_BONE || item == CHAIN_OF_A_THOUSAND_MILES;
	}

	public static void activate(ServerPlayer player) {
		Item held = player.getMainHandItem().getItem();
		int index = indexOf(held);
		if (index < 0) return;
		if (JJK.isTechniqueDisabled(player)) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Your abilities are suppressed."), true);
			return;
		}
		String abilityId = TOOL_IDS[index];
		long now = player.level().getServer().getTickCount();
		long expiresAt = PLAYER_COOLDOWNS.getOrDefault(player.getUUID(), Map.of()).getOrDefault(abilityId, 0L);
		if (expiresAt > now) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal(abilityName(index) + " recharges in "
					+ Math.max(1, (expiresAt - now + 19) / 20) + " seconds."), true);
			return;
		}

		switch (index) {
			case 0 -> armNextHit(player, PLAYFUL_CLOUD, 160L, "Raw Power armed for your next hit.");
			case 1 -> armNextHit(player, SPLIT_SOUL_KATANA, 200L, "Soul Splitter armed for your next hit.");
			case 2 -> armNextHit(player, INVERTED_SPEAR_OF_HEAVEN, 300L,
					"Technique Nullification armed for your next hit.");
			case 3 -> releaseKineticStorage(player, abilityId, now);
			case 4 -> extendChain(player, abilityId, now);
			default -> { }
		}
	}

	private static void armNextHit(ServerPlayer player, Item item, long cooldownTicks, String message) {
		long now = player.level().getServer().getTickCount();
		String id = BuiltInRegistries.ITEM.getKey(item).getPath();
		ARMED_HITS.put(player.getUUID(), new ArmedHit(item, now + ARM_TICKS));
		startCooldown(player, id, now, cooldownTicks);
		player.sendSystemMessage(net.minecraft.network.chat.Component.literal(message), true);
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage,
			float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0 || APPLYING_KINETIC_STRIKE.get()) return;
		if (source.getEntity() instanceof ServerPlayer attacker && source.getDirectEntity() == attacker
				&& isCursedTool(attacker.getMainHandItem())) {
			if (attacker.getMainHandItem().is(DRAGON_BONE)) addKineticStorage(attacker, damageTaken);
			ArmedHit armed = ARMED_HITS.get(attacker.getUUID());
			if (armed != null) applyArmedHit(attacker, victim, source, baseDamage, damageTaken, armed);
		}
		if (victim instanceof ServerPlayer defender && defender.getMainHandItem().is(DRAGON_BONE)) {
			addKineticStorage(defender, damageTaken);
		}
	}

	private static void applyArmedHit(ServerPlayer attacker, LivingEntity victim, DamageSource source,
			float baseDamage, float damageTaken, ArmedHit armed) {
		long now = attacker.level().getServer().getTickCount();
		if (now > armed.expiresAt() || attacker.getMainHandItem().getItem() != armed.item()) {
			ARMED_HITS.remove(attacker.getUUID());
			return;
		}
		ARMED_HITS.remove(attacker.getUUID());
		if (armed.item() == PLAYFUL_CLOUD) {
			if (victim.getArmorValue() > 0 || victim.hasEffect(MobEffects.RESISTANCE)) {
				// A second, smaller hit in the same tick is discarded by vanilla's hurt cooldown.
				// Make this hit 150% of the original so only the 50% bonus is applied.
				victim.hurtServer(attacker.level(), attacker.damageSources().playerAttack(attacker), baseDamage * 1.5f);
				TechniqueVfx.cursedToolStrike(attacker.level(), victim.position(), 0xE7B74D);
			}
		} else if (armed.item() == SPLIT_SOUL_KATANA) {
			float armorBypass = baseDamage * 0.4f * Math.min(1.0f, victim.getArmorValue() / 20.0f);
			float heavyArmorBonus = victim.getArmorValue() >= 15 ? 4.0f : 0.0f;
			float extra = armorBypass + heavyArmorBonus;
			if (extra > 0) {
				// Push past the first hit's hurt cooldown; the bypassed difference is the bonus.
				victim.hurtServer(attacker.level(), attacker.damageSources().source(ModDamageTypes.SOUL_SPLIT,
						attacker, attacker), baseDamage + extra);
			}
			TechniqueVfx.cursedToolStrike(attacker.level(), victim.position(), 0xB8D3E8);
		} else if (armed.item() == INVERTED_SPEAR_OF_HEAVEN && victim instanceof ServerPlayer target) {
			JJK.disableTechnique(target, 3_000L);
			TechniqueVfx.cursedToolStrike(attacker.level(), victim.position(), 0xEAC64F);
		}
	}

	private static void addKineticStorage(ServerPlayer player, float damage) {
		float current = KINETIC_STORAGE.getOrDefault(player.getUUID(), 0.0f);
		KINETIC_STORAGE.put(player.getUUID(), Math.min(MAX_KINETIC_STORAGE, current + damage));
	}

	private static void releaseKineticStorage(ServerPlayer player, String abilityId, long now) {
		float stored = KINETIC_STORAGE.getOrDefault(player.getUUID(), 0.0f);
		if (stored <= 0.0f) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Dragon-Bone has no stored energy yet."), true);
			return;
		}
		LivingEntity target = findLookTarget(player, 5.0);
		if (target == null) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Aim at an enemy within 5 blocks to release the stored force."), true);
			return;
		}
		KINETIC_STORAGE.remove(player.getUUID());
		startCooldown(player, abilityId, now, 240L);
		TechniqueVfx.cursedToolStrike(player.level(), target.position(), 0xF28A38);
		APPLYING_KINETIC_STRIKE.set(true);
		try {
			target.hurtServer(player.level(), player.damageSources().playerAttack(player), 4.0f + stored * 0.5f);
		} finally {
			APPLYING_KINETIC_STRIKE.set(false);
		}
	}

	private static void extendChain(ServerPlayer player, String abilityId, long now) {
		LivingEntity target = findLookTarget(player, 24.0);
		if (target != null) {
			Vec3 pull = player.getEyePosition().subtract(target.position()).normalize();
			target.setDeltaMovement(target.getDeltaMovement().add(pull.x * 1.25, Math.max(0.25, pull.y * 1.25), pull.z * 1.25));
			TechniqueVfx.chainExtension(player.level(), player.getEyePosition(), target.position());
			startCooldown(player, abilityId, now, 160L);
			return;
		}
		HitResult hit = player.pick(32.0, 1.0f, false);
		if (!(hit instanceof BlockHitResult blockHit)) {
			player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Aim at an enemy or a block to use Infinite Extension."), true);
			return;
		}
		Vec3 direction = blockHit.getLocation().subtract(player.getEyePosition()).normalize();
		player.setDeltaMovement(player.getDeltaMovement().add(direction.scale(1.35)));
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
		TechniqueVfx.chainExtension(player.level(), player.getEyePosition(), blockHit.getLocation());
		startCooldown(player, abilityId, now, 160L);
	}

	private static LivingEntity findLookTarget(ServerPlayer player, double range) {
		Vec3 start = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 end = start.add(direction.scale(range));
		return player.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1.25),
				entity -> entity != player && entity.isAlive() && player.hasLineOfSight(entity))
			.stream()
			.filter(entity -> {
				Vec3 to = entity.getBoundingBox().getCenter().subtract(start);
				double along = to.dot(direction);
				return along >= 0 && along <= range && to.distanceToSqr(direction.scale(along)) <= 1.25 * 1.25;
			})
			.min((first, second) -> Double.compare(first.position().distanceToSqr(start), second.position().distanceToSqr(start)))
			.orElse(null);
	}

	private static void startCooldown(ServerPlayer player, String abilityId, long now, long cooldownTicks) {
		PLAYER_COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>())
				.put(abilityId, now + cooldownTicks);
	}

	private static String abilityName(int index) {
		return switch (index) {
			case 0 -> "Raw Power";
			case 1 -> "Soul Splitter";
			case 2 -> "Technique Nullification";
			case 3 -> "Kinetic Storage";
			default -> "Infinite Extension";
		};
	}

	private static int indexOf(Item item) {
		if (item == PLAYFUL_CLOUD) return 0;
		if (item == SPLIT_SOUL_KATANA) return 1;
		if (item == INVERTED_SPEAR_OF_HEAVEN) return 2;
		if (item == DRAGON_BONE) return 3;
		if (item == CHAIN_OF_A_THOUSAND_MILES) return 4;
		return -1;
	}

	static void clear(ServerPlayer player) {
		PLAYER_COOLDOWNS.remove(player.getUUID());
		ARMED_HITS.remove(player.getUUID());
		KINETIC_STORAGE.remove(player.getUUID());
	}

	private record ArmedHit(Item item, long expiresAt) { }

	private static final class CursedToolItem extends Item {
		private CursedToolItem(Properties properties) { super(properties); }
		@Override public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			if (attacker instanceof ServerPlayer player) stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
	}

	public record ToolAbilityPayload() implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return TOOL_ABILITY_TYPE; }
	}
}
