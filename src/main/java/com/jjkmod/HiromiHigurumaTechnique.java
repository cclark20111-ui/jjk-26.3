package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class HiromiHigurumaTechnique {
	private static final int CURSED_ENERGY_CONFISCATION_COST = 30;
	private static final int CONFISCATION_COST = 15;
	private static final int ABILITY_COOLDOWN_TICKS = 400;
	private static final int ENERGY_CONFISCATION_DURATION_TICKS = 400;
	private static final int WEAPON_CONFISCATION_DURATION_TICKS = 300;
	private static final int EVIDENCE_COLLECTION_REDUCTION_TICKS = 10;

	private static final Map<UUID, Boolean> ENERGY_CONFISCATION_ARMED = new HashMap<>();
	private static final Map<UUID, Boolean> CONFISCATION_ARMED = new HashMap<>();
	private static final Map<UUID, ConfiscatedWeapon> CONFISCATED_WEAPONS = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("hiromi_higuruma"), Component.literal("Hiromi Higuruma"),
			Component.literal("A judicious sorcerer who confiscates cursed energy and weapons."),
			Component.literal("50 CE. Evidence Collection reduces Cursed Energy Confiscation's remaining cooldown by 0.5 seconds whenever you take damage. Cursed Energy Confiscation arms your next successful direct melee hit to remove a player target's CE and suppress their technique for 20 seconds. Confiscation arms your next successful direct melee hit to remove a player's held weapon for 15 seconds. Both abilities cost CE and have a 20-second cooldown."),
			50,
			List.of(
					new Ability(JJK.id("cursed_energy_confiscation"), Component.literal("Cursed Energy Confiscation"),
							Component.literal("Arm your next successful melee hit to reduce a player target's CE to zero and suppress their cursed technique for 20 seconds. Costs 30 CE; 20-second cooldown."),
							Items.BOOK, CURSED_ENERGY_CONFISCATION_COST, ABILITY_COOLDOWN_TICKS,
							player -> !ENERGY_CONFISCATION_ARMED.getOrDefault(player.getUUID(), false),
							Component.literal("Cursed Energy Confiscation is already armed."),
							HiromiHigurumaTechnique::armEnergyConfiscation,
							player -> TechniqueVfx.higurumaConfiscation(
									(net.minecraft.server.level.ServerLevel) player.level(), player.position()), null),
					new Ability(JJK.id("confiscation"), Component.literal("Confiscation"),
							Component.literal("Arm your next successful melee hit to confiscate a player's held weapon for 15 seconds. Costs 15 CE; 20-second cooldown."),
							Items.IRON_BARS, CONFISCATION_COST, ABILITY_COOLDOWN_TICKS,
							player -> !CONFISCATION_ARMED.getOrDefault(player.getUUID(), false),
							Component.literal("Confiscation is already armed."),
							HiromiHigurumaTechnique::armConfiscation,
							player -> TechniqueVfx.higurumaConfiscation(
									(net.minecraft.server.level.ServerLevel) player.level(), player.position()), null)),
			HiromiHigurumaTechnique::applyPassive);

	private HiromiHigurumaTechnique() { }

	private static void applyPassive(ServerPlayer player) { }

	private static void armEnergyConfiscation(ServerPlayer player) {
		ENERGY_CONFISCATION_ARMED.put(player.getUUID(), true);
		player.sendSystemMessage(Component.literal("Cursed Energy Confiscation armed. Hit a player to confiscate their CE."), true);
	}

	private static void armConfiscation(ServerPlayer player) {
		CONFISCATION_ARMED.put(player.getUUID(), true);
		player.sendSystemMessage(Component.literal("Confiscation armed. Hit a player to take their held weapon."), true);
	}

	static void afterDamage(LivingEntity victim, DamageSource source,
			float baseDamage, float damageTaken, boolean blocked) {
		if (victim instanceof ServerPlayer player && isHiguruma(player) && damageTaken > 0.0f && !blocked) {
			JJK.reduceCooldown(player, JJK.id("cursed_energy_confiscation"), 0,
					EVIDENCE_COLLECTION_REDUCTION_TICKS);
		}

		if (blocked || damageTaken <= 0.0f || !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isHiguruma(attacker)
				|| !(victim instanceof ServerPlayer target) || target == attacker) return;

		UUID attackerId = attacker.getUUID();
		if (ENERGY_CONFISCATION_ARMED.remove(attackerId) != null) {
			JJK.disableTechnique(target, ENERGY_CONFISCATION_DURATION_TICKS * 50L);
			JJK.setCursedEnergy(target, 0, TechniqueRegistry.find(
					net.minecraft.resources.Identifier.tryParse(target.getAttachedOrCreate(JJK.TECHNIQUE)))
					.map(Technique::maxCursedEnergy).orElse(0));
			attacker.sendSystemMessage(Component.literal("Cursed energy confiscated from "
					+ target.getName().getString() + " for 20 seconds."), true);
			TechniqueVfx.higurumaConfiscation((net.minecraft.server.level.ServerLevel) target.level(), target.position());
		}
		if (CONFISCATION_ARMED.remove(attackerId) != null) confiscateWeapon(attacker, target);
	}

	private static void confiscateWeapon(ServerPlayer attacker, ServerPlayer target) {
		UUID targetId = target.getUUID();
		if (CONFISCATED_WEAPONS.containsKey(targetId)) {
			attacker.sendSystemMessage(Component.literal("That player's weapon is already confiscated."), true);
			return;
		}

		ItemStack held = target.getMainHandItem();
		if (held.isEmpty() || !isWeapon(held)) {
			attacker.sendSystemMessage(Component.literal(target.getName().getString()
					+ " is not holding a weapon."), true);
			return;
		}

		long expiresAt = target.level().getServer().getTickCount() + WEAPON_CONFISCATION_DURATION_TICKS;
		CONFISCATED_WEAPONS.put(targetId,
				new ConfiscatedWeapon(held.copy(), expiresAt));
		target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		target.getInventory().setChanged();
		target.containerMenu.broadcastChanges();
		attacker.sendSystemMessage(Component.literal("Confiscated " + target.getName().getString()
				+ "'s weapon for 15 seconds."), true);
		target.sendSystemMessage(Component.literal("Your held weapon has been confiscated for 15 seconds."), true);
		TechniqueVfx.higurumaConfiscation((net.minecraft.server.level.ServerLevel) target.level(), target.position());
	}

	private static boolean isWeapon(ItemStack stack) {
		return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(DragonBoneKatana.ITEM)
				|| stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
				|| stack.is(Items.TRIDENT) || stack.is(Items.MACE);
	}

	static void tickServer(MinecraftServer server, long tick) {
		CONFISCATED_WEAPONS.entrySet().removeIf(entry -> {
			if (tick < entry.getValue().expiresAt()) return false;
			ServerPlayer target = server.getPlayerList().getPlayer(entry.getKey());
			if (target == null) return false;
			restoreWeapon(target, entry.getValue());
			return true;
		});
	}

	static void serverStopping(MinecraftServer server) {
		for (UUID playerId : List.copyOf(CONFISCATED_WEAPONS.keySet())) {
			ServerPlayer target = server.getPlayerList().getPlayer(playerId);
			ConfiscatedWeapon confiscated = CONFISCATED_WEAPONS.remove(playerId);
			if (target != null && confiscated != null) restoreWeapon(target, confiscated);
		}
	}

	private static void restoreWeapon(ServerPlayer target, ConfiscatedWeapon confiscated) {
		ItemStack weapon = confiscated.stack().copy();
		if (target.getMainHandItem().isEmpty()) {
			target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, weapon);
		} else if (!target.getInventory().add(weapon)) {
			net.minecraft.world.entity.item.ItemEntity dropped = new net.minecraft.world.entity.item.ItemEntity(
					target.level(), target.getX(), target.getY(), target.getZ(), weapon);
			target.level().addFreshEntity(dropped);
		}
		target.getInventory().setChanged();
		target.containerMenu.broadcastChanges();
		target.sendSystemMessage(Component.literal("Your confiscated weapon has been returned."), true);
	}

	static void disconnect(ServerPlayer player) {
		ConfiscatedWeapon confiscated = CONFISCATED_WEAPONS.remove(player.getUUID());
		if (confiscated != null) restoreWeapon(player, confiscated);
		clear(player);
	}

	static void afterDeath(LivingEntity victim, DamageSource source) {
		if (victim instanceof ServerPlayer player && isHiguruma(player)) clear(player);
	}

	static void clear(ServerPlayer player) {
		ENERGY_CONFISCATION_ARMED.remove(player.getUUID());
		CONFISCATION_ARMED.remove(player.getUUID());
	}

	private static boolean isHiguruma(ServerPlayer player) {
		return TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	private record ConfiscatedWeapon(ItemStack stack, long expiresAt) { }
}
