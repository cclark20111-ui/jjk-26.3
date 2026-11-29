package com.jjkmod;

import java.util.List;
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
import java.util.ArrayList;

/** Small vanilla chest picker; no custom screen is required. */
public final class TechniquePickerMenu extends ChestMenu {
	private final List<Technique> techniques;

	private TechniquePickerMenu(MenuType<?> type, int id, Inventory inventory, SimpleContainer container,
			int rows, List<Technique> techniques) {
		super(type, id, inventory, container, rows);
		this.techniques = techniques;
	}

	public static void open(ServerPlayer player) {
		List<Technique> techniques = TechniqueRegistry.all();
		int rows = Math.max(1, Math.min(6, (techniques.size() + 8) / 9));
		MenuType<?> type = switch (rows) {
			case 1 -> MenuType.GENERIC_9x1;
			case 2 -> MenuType.GENERIC_9x2;
			case 3 -> MenuType.GENERIC_9x3;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			default -> MenuType.GENERIC_9x6;
		};
		SimpleContainer container = new SimpleContainer(rows * 9);
		for (int slot = 0; slot < techniques.size() && slot < container.getContainerSize(); slot++) {
			Technique technique = techniques.get(slot);
			ItemStack icon = new ItemStack(technique.abilities().isEmpty() ? Items.ENCHANTED_BOOK : technique.abilities().getFirst().icon());
			icon.set(DataComponents.CUSTOM_NAME, technique.name());
			List<Component> lore = new ArrayList<>();
			lore.add(technique.shortDescription());
			lore.add(technique.description());
			for (Ability ability : technique.abilities()) {
				lore.add(Component.literal(ability.name().getString() + " (" + ability.cursedEnergyCost()
						+ " CE): " + ability.description().getString()));
			}
			lore.add(Component.literal("Maximum cursed energy: " + technique.maxCursedEnergy() + " CE"));
			lore.add(Component.literal("Click to choose"));
			icon.set(DataComponents.LORE, new ItemLore(lore));
			container.setItem(slot, icon);
		}
		player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
				new TechniquePickerMenu(type, id, inventory, container, rows, techniques),
				Component.literal("Choose a Cursed Technique")));
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (!(player instanceof ServerPlayer serverPlayer) || input != ContainerInput.PICKUP || button != 0
				|| slot < 0 || slot >= techniques.size()) return;
		JJK.chooseTechnique(serverPlayer, techniques.get(slot).id().toString());
		serverPlayer.closeContainer();
	}
}
