package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.List;

public final class HanaKurusuTechnique {
	static final net.minecraft.resources.Identifier TECHNIQUE_EXTINGUISHMENT = JJK.id("technique_extinguishment");
	static final net.minecraft.resources.Identifier JACOBS_LADDER = JJK.id("jacobs_ladder");

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("hana_kurusu"),
			Component.literal("Hana Kurusu"),
			Component.literal("An angelic technique that can nullify cursed techniques."),
			Component.literal("60 CE. Passive: Angelic Wings negate fall damage from falls over 4 blocks."),
			60,
			List.of(
					new Ability(TECHNIQUE_EXTINGUISHMENT, Component.literal("Technique Extinguishment"),
							Component.literal("Activate, then punch the first player with an empty hand to set their CE to 0 and suppress their abilities and passives for 8 seconds. Costs 15 CE; 35 second cooldown."),
							Items.FEATHER, 15, 700,
							player -> player.getMainHandItem().isEmpty(),
							Component.literal("Use an empty hand to activate Technique Extinguishment."),
							player -> JJK.armHanaAbility(player, TECHNIQUE_EXTINGUISHMENT),
							TechniqueVfx::techniqueExtinguishment, null),
					new Ability(JACOBS_LADDER, Component.literal("Jacob's Ladder"),
							Component.literal("Activate, then hit an entity to center a world-height beam. Entities within 5 blocks take 8 true damage, rise up to 1.5 blocks, and have their CE, abilities, and passives suppressed for 20 seconds. Costs 60 CE; 120 second cooldown."),
							Items.END_ROD, 60, 2400, player -> true, Component.empty(),
							player -> JJK.armHanaAbility(player, JACOBS_LADDER),
							TechniqueVfx::jacobsLadderActivation, null)),
			HanaKurusuTechnique::applyPassive);

	private HanaKurusuTechnique() { }

	static boolean isHana(Player player) {
		return player instanceof ServerPlayer serverPlayer
				&& TECHNIQUE.id().toString().equals(serverPlayer.getAttachedOrCreate(JJK.TECHNIQUE));
	}

	private static void applyPassive(ServerPlayer player) {
		// Angelic Wings is applied by the fall-damage hook.
	}
}
