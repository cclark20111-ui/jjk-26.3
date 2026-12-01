package com.jjkmod;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

public final class ModDamageTypes {
	public static final ResourceKey<DamageType> JACOBS_LADDER =
			ResourceKey.create(Registries.DAMAGE_TYPE, JJK.id("jacobs_ladder"));
	public static final ResourceKey<DamageType> IORI_EXPLOSION =
			ResourceKey.create(Registries.DAMAGE_TYPE, JJK.id("iori_explosion"));
	public static final ResourceKey<DamageType> SOUL_SPLIT =
			ResourceKey.create(Registries.DAMAGE_TYPE, JJK.id("soul_split"));

	private ModDamageTypes() { }
}
