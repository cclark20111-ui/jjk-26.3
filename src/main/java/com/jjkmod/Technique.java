package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** A selectable technique with one or more abilities. */
public record Technique(Identifier id, Component name, Component shortDescription, Component description,
		int maxCursedEnergy, List<Ability> abilities, Consumer<ServerPlayer> passive) {
	public Technique { abilities = List.copyOf(abilities); }
}
