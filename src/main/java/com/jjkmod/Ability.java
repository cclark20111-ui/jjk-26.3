package com.jjkmod;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.Objects;

/** Every registered ability supplies its activation VFX; repeatAction marks a toggleable one-press mode. */
public record Ability(Identifier id, Component name, Component description, Item icon, int cursedEnergyCost,
		int cooldownTicks, Predicate<ServerPlayer> requirement, Component requirementMessage,
		Consumer<ServerPlayer> action, Consumer<ServerPlayer> visualEffect,
		Consumer<ServerPlayer> repeatAction) {
	public Ability {
		Objects.requireNonNull(visualEffect, "Every ability must register an activation VFX");
	}
}
