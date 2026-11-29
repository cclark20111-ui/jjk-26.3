package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

import java.util.List;

public final class ShokoIeiriTechnique {
	public static final net.minecraft.resources.Identifier REVERSE_TECHNIQUE = JJK.id("reverse_cursed_technique");
	public static final Technique TECHNIQUE = new Technique(
			JJK.id("shoko_ieiri"),
			Component.literal("Shoko Ieiri"),
			Component.literal("A healer who can restore allies and strengthen a group."),
			Component.literal("100 CE. Passive: Regeneration I."),
			100,
			List.of(
					new Ability(REVERSE_TECHNIQUE, Component.literal("Reverse Cursed Technique"),
							Component.literal("Activate, then punch a player to heal them for 4 hearts and grant Regeneration I for 11 seconds. Press again to self-cast. Costs 40 CE."),
							Items.GHAST_TEAR, 40, 0, player -> true, Component.empty(),
							ShokoIeiriTechnique::enterReverseTechnique,
							TechniqueVfx::reverseTechnique, ShokoIeiriTechnique::selfReverseTechnique),
					new Ability(JJK.id("mass_treatment"), Component.literal("Mass Treatment"),
							Component.literal("Creates an invisible 6-block aura around Shoko for 11 seconds, giving nearby living entities Regeneration I and Absorption I. Costs 50 CE."),
							Items.GOLDEN_APPLE, 50, 0, player -> true, Component.empty(),
							ShokoIeiriTechnique::massTreatment, TechniqueVfx::massTreatment, null)),
			ShokoIeiriTechnique::applyPassive);

	private ShokoIeiriTechnique() { }

	private static void enterReverseTechnique(ServerPlayer player) {
		player.sendSystemMessage(Component.literal(
				"RCT ready: punch a player with an empty hand to heal them, or press the ability again to heal yourself."), true);
	}

	private static void selfReverseTechnique(ServerPlayer player) {
		applyReverseTechnique(player);
		player.sendSystemMessage(Component.literal("Reverse Cursed Technique healed you."), true);
	}

	private static void applyReverseTechnique(ServerPlayer target) {
		target.heal(8.0f);
		target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 220, 0, true, false, false));
	}

	static void applyToPunchedPlayer(ServerPlayer healer, ServerPlayer target) {
		applyReverseTechnique(target);
		healer.sendSystemMessage(Component.literal("You healed " + target.getName().getString() + "."), true);
		target.sendSystemMessage(Component.literal("Shoko healed you with Reverse Cursed Technique."), true);
		TechniqueVfx.reverseTechniqueHeal(target);
	}

	private static void massTreatment(ServerPlayer caster) {
		JJK.startMassTreatment(caster);
	}

	static void tickMassTreatment(ServerPlayer caster) {
		var level = caster.level();
		var area = caster.getBoundingBox().inflate(6.0);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				candidate -> candidate.distanceToSqr(caster) <= 36.0)) {
			MobEffectInstance regeneration = target.getEffect(MobEffects.REGENERATION);
			if (regeneration == null || regeneration.getDuration() <= 40) {
				target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 220, 0, true, false, false));
			}
			MobEffectInstance absorption = target.getEffect(MobEffects.ABSORPTION);
			if (absorption == null || absorption.getDuration() <= 40) {
				target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 220, 0, true, false, false));
			}
		}
	}

	private static void applyPassive(ServerPlayer player) {
		MobEffectInstance regeneration = player.getEffect(MobEffects.REGENERATION);
		if (regeneration == null || regeneration.getDuration() <= 40) {
			player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 220, 0, true, false, false));
		}
	}
}
