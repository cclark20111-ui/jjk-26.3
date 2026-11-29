package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class KasumiMiwaTechnique {
	static final double SIMPLE_DOMAIN_RADIUS = 3.5;

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("kasumi_miwa"),
			Component.literal("Kasumi Miwa"),
			Component.literal("A sword-focused technique with a simple defensive domain."),
			Component.literal("70 CE. Passive: Haste I while holding a sword; Weakness I while holding an axe."),
			70,
			java.util.List.of(
					new Ability(JJK.id("sword_sweep"), Component.literal("Sword Sweep"),
							Component.literal("Hits every player in a 3-block radius for 3 damage. Costs 15 CE; 8 second cooldown."),
							Items.IRON_SWORD, 15, 160, KasumiMiwaTechnique::holdingSword,
							Component.literal("Hold a sword to use Sword Sweep."), KasumiMiwaTechnique::swordSweep,
							TechniqueVfx::swordSweep, null),
					new Ability(JJK.id("simple_domain"), Component.literal("Simple Domain"),
							Component.literal("Cancels hostile hits in a 3.5-block radius and reflects half their damage. Costs 40 CE, then drains 2 CE per second."),
							Items.SHIELD, 40, 0,
							player -> holdingSword(player) && !JJK.hasSimpleDomain(player),
							Component.literal("Hold a sword and make sure Simple Domain is not already active."),
							JJK::startSimpleDomain, TechniqueVfx::simpleDomainActivation, null)),
			KasumiMiwaTechnique::applyPassive);

	private KasumiMiwaTechnique() { }

	static boolean holdingSword(Player player) {
		return isInTag(player.getMainHandItem(), ItemTags.SWORDS);
	}

	private static boolean isInTag(ItemStack stack, net.minecraft.tags.TagKey<Item> tag) {
		return stack.is(holder -> holder.is(tag));
	}

	private static void swordSweep(ServerPlayer player) {
		var level = player.level();
		var range = player.getBoundingBox().inflate(3.0);
		for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, range,
				candidate -> candidate != player && candidate.distanceToSqr(player) <= 9.0)) {
			target.hurtServer(level, player.damageSources().playerAttack(player), 3.0f);
		}
	}

	private static void applyPassive(ServerPlayer player) {
		ItemStack held = player.getMainHandItem();
		if (isInTag(held, ItemTags.SWORDS)) {
			player.addEffect(new MobEffectInstance(MobEffects.HASTE, 3, 0, true, false, false));
		} else if (isInTag(held, ItemTags.AXES)) {
			player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 3, 0, true, false, false));
		}
	}
}
