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

final class MahitoSelectionMenu extends ChestMenu {
	private static final List<MahitoTechnique.Form> FORMS = List.of(MahitoTechnique.Form.values());

	private MahitoSelectionMenu(int id, Inventory inventory, SimpleContainer container) {
		super(MenuType.GENERIC_9x1, id, inventory, container, 1);
	}

	static void open(ServerPlayer player) {
		SimpleContainer container = new SimpleContainer(9);
		for (int slot = 0; slot < FORMS.size(); slot++) {
			MahitoTechnique.Form form = FORMS.get(slot);
			ItemStack icon = new ItemStack(icon(form));
			icon.set(DataComponents.CUSTOM_NAME, Component.literal(form.displayName));
			icon.set(DataComponents.LORE, new ItemLore(List.of(
					Component.literal("Soul Selection form"),
					Component.literal("Activation cost: " + form.cost + " CE"),
					Component.literal("Lasts 10 seconds"),
					Component.literal("Click to select and activate").withStyle(net.minecraft.ChatFormatting.GRAY))));
			container.setItem(slot, icon);
		}
		player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
				new MahitoSelectionMenu(id, inventory, container), Component.literal("Soul Selection")));
	}

	private static net.minecraft.world.item.Item icon(MahitoTechnique.Form form) {
		return switch (form) {
			case WINGS -> Items.FEATHER;
			case CLUBS -> Items.MACE;
			case HEIGHT_SHORTEN -> Items.RABBIT_FOOT;
			case DAGGERS -> Items.IRON_SWORD;
			case WHIPS -> Items.LEAD;
		};
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (!(player instanceof ServerPlayer serverPlayer) || input != ContainerInput.PICKUP || button != 0) return;
		if (!MahitoTechnique.TECHNIQUE.id().toString()
				.equals(serverPlayer.getAttachedOrCreate(JJK.TECHNIQUE))) {
			serverPlayer.closeContainer();
			return;
		}
		if (slot < 0 || slot >= FORMS.size()) return;
		MahitoTechnique.selectAndActivate(serverPlayer, FORMS.get(slot));
		serverPlayer.closeContainer();
	}
}
