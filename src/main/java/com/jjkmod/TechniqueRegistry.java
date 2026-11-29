package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Optional;

public final class TechniqueRegistry {
	public static final Technique KASUMI_MIWA = KasumiMiwaTechnique.TECHNIQUE;
	public static final Technique SHOKO_IEIRI = ShokoIeiriTechnique.TECHNIQUE;
	public static final Technique HARUTA_SHIGEMO = HarutaShigemoTechnique.TECHNIQUE;
	public static final Technique HANA_KURUSU = HanaKurusuTechnique.TECHNIQUE;
	private static final List<Technique> TECHNIQUES = List.of(KASUMI_MIWA, SHOKO_IEIRI, HARUTA_SHIGEMO, HANA_KURUSU);

	private TechniqueRegistry() { }
	public static List<Technique> all() { return TECHNIQUES; }
	public static Optional<Technique> find(Identifier id) {
		return TECHNIQUES.stream().filter(technique -> technique.id().equals(id)).findFirst();
	}
	public static Optional<Ability> findAbility(Identifier id) {
		return TECHNIQUES.stream().flatMap(technique -> technique.abilities().stream())
				.filter(ability -> ability.id().equals(id)).findFirst();
	}
}
