package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

public final class HarutaShigemoTechnique {
	public static final Technique TECHNIQUE = new Technique(
			JJK.id("haruta_shigemo"),
			Component.literal("Haruta Shigemo"),
			Component.literal("A sword user protected by stored miracles."),
			Component.literal("40 CE. Passives: Miracle Accumulation, Miracle Usage, Sneak Attack, and the Haruta sword appearance."),
			40,
			List.of(
					new Ability(JJK.id("trick_shot"), Component.literal("Trick Shot"),
							Component.literal("Throw your held sword up to 10 blocks. It returns after 5 seconds and deals 75% of your sword's melee damage plus 2 damage. Costs 10 CE; 12 second ability cooldown."),
							Items.IRON_SWORD, 10, 240,
							player -> holdingSword(player) && !JJK.hasThrownSword(player),
							Component.literal("Hold a sword to use Trick Shot."), JJK::startTrickShot,
							TechniqueVfx::trickShot, null),
					new Ability(JJK.id("interception"), Component.literal("Interception"),
							Component.literal("Deflects incoming projectiles for 4 seconds while you hold a sword. Costs 10 CE; 11 second cooldown."),
							Items.SHIELD, 10, 220, HarutaShigemoTechnique::holdingSword,
							Component.literal("Hold a sword to use Interception."), JJK::startInterception,
							TechniqueVfx::interception, null)),
			HarutaShigemoTechnique::applyPassive);

	private HarutaShigemoTechnique() { }

	static boolean holdingSword(Player player) {
		ItemStack held = player.getMainHandItem();
		return !held.isEmpty() && held.is(holder -> holder.is(ItemTags.SWORDS));
	}

	private static void applyPassive(ServerPlayer player) {
		JJK.tickMiracleAccumulation(player, player.level().getServer().getTickCount());
	}
}
