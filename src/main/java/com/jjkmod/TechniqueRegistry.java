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
	public static final Technique RANTA_ZENIN = RantaZeninTechnique.TECHNIQUE;
	public static final Technique JIRO_AWASAKA = JiroAwasakaTechnique.TECHNIQUE;
	public static final Technique IORI_HAZENOKI = IoriHazenokiTechnique.TECHNIQUE;
	public static final Technique RYU_ISHIGORI = RyuIshigoriTechnique.TECHNIQUE;
	public static final Technique MAKI_ZENIN = MakiZeninTechnique.TECHNIQUE;
	public static final Technique TAKUMA_INO = InoTakumaTechnique.TECHNIQUE;
	public static final Technique REMI = RemiTechnique.TECHNIQUE;
	public static final Technique UTAHIME_IORI = UtahimeIoriTechnique.TECHNIQUE;
	public static final Technique AOI_TODO = AoiTodoTechnique.TECHNIQUE;
	public static final Technique SATORU_GOJO = SatoruGojoTechnique.TECHNIQUE;
	public static final Technique TOJI_FUSHIGURO = TojiFushiguroTechnique.TECHNIQUE;
	public static final Technique HAJIME_KASHIMO = HajimeKashimoTechnique.TECHNIQUE;
	public static final Technique HIROMI_HIGURUMA = HiromiHigurumaTechnique.TECHNIQUE;
	public static final Technique TOGE_INUMAKI = TogeInumakiTechnique.TECHNIQUE;
	public static final Technique MEGUMI_FUSHIGURO = MegumiFushiguroTechnique.TECHNIQUE;
	public static final Technique NAOYA_ZENIN = NaoyaZeninTechnique.TECHNIQUE;
	public static final Technique CHOSO = ChosoTechnique.TECHNIQUE;
	public static final Technique MAHITO = MahitoTechnique.TECHNIQUE;
	private static final List<Technique> TECHNIQUES = List.of(KASUMI_MIWA, SHOKO_IEIRI, HARUTA_SHIGEMO, HANA_KURUSU,
			RANTA_ZENIN, JIRO_AWASAKA, IORI_HAZENOKI, RYU_ISHIGORI, MAKI_ZENIN, TAKUMA_INO, REMI, UTAHIME_IORI,
			AOI_TODO, SATORU_GOJO, TOJI_FUSHIGURO, HAJIME_KASHIMO, HIROMI_HIGURUMA, TOGE_INUMAKI,
			MEGUMI_FUSHIGURO, NAOYA_ZENIN, CHOSO, MAHITO);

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
