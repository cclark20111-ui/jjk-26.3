package com.jjkmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

final class MegumiSelectionMenu extends ChestMenu {
	private static final List<MegumiFushiguroTechnique.Shikigami> SHIKIGAMI =
			List.of(MegumiFushiguroTechnique.Shikigami.values());
	private static final int DISMISS_SLOT = 6;

	private MegumiSelectionMenu(int id, Inventory inventory, SimpleContainer container) {
		super(MenuType.GENERIC_9x1, id, inventory, container, 1);
	}

	static void open(ServerPlayer player) {
		SimpleContainer container = new SimpleContainer(9);
		for (int slot = 0; slot < SHIKIGAMI.size(); slot++) {
			var shikigami = SHIKIGAMI.get(slot);
			ItemStack icon = new ItemStack(icon(shikigami));
			icon.set(DataComponents.CUSTOM_NAME, Component.literal(shikigami.displayName));
			icon.set(DataComponents.LORE, new ItemLore(List.of(
					Component.literal("Cost: " + shikigami.cost + " CE"),
					Component.literal("Cooldown: " + (shikigami.cooldown / 20) + " seconds"),
					Component.literal("Click to select").withStyle(net.minecraft.ChatFormatting.GRAY))));
			container.setItem(slot, icon);
		}
		ItemStack dismiss = new ItemStack(Items.BARRIER);
		dismiss.set(DataComponents.CUSTOM_NAME, Component.literal("Dismiss Shadow Summons"));
		dismiss.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Dismisses your active shikigami"),
				Component.literal("Restores 40 CE").withStyle(net.minecraft.ChatFormatting.GREEN))));
		container.setItem(DISMISS_SLOT, dismiss);
		player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
				new MegumiSelectionMenu(id, inventory, container), Component.literal("Shadow Selection")));
	}

	private static net.minecraft.world.item.Item icon(MegumiFushiguroTechnique.Shikigami shikigami) {
		return switch (shikigami) {
			case DIVINE_DOGS -> Items.BONE;
			case NUE -> Items.PHANTOM_MEMBRANE;
			case TOAD -> Items.SLIME_BALL;
			case RABBIT_ESCAPE -> Items.RABBIT_FOOT;
			case MAX_ELEPHANT -> Items.RAVAGER_SPAWN_EGG;
			case ROUND_DEER -> Items.GOLDEN_CARROT;
		};
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (!(player instanceof ServerPlayer serverPlayer) || input != ContainerInput.PICKUP || button != 0) return;
		if (!MegumiFushiguroTechnique.TECHNIQUE.id().toString()
				.equals(serverPlayer.getAttachedOrCreate(JJK.TECHNIQUE))) {
			serverPlayer.closeContainer();
			return;
		}
		if (slot == DISMISS_SLOT) {
			MegumiFushiguroTechnique.dismiss(serverPlayer, true);
			serverPlayer.closeContainer();
			return;
		}
		if (slot < 0 || slot >= SHIKIGAMI.size()) return;
		MegumiFushiguroTechnique.select(serverPlayer, SHIKIGAMI.get(slot));
		serverPlayer.closeContainer();
	}
}
