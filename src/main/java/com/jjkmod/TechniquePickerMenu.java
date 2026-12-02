package com.jjkmod;

import java.util.List;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import java.util.ArrayList;

/** Small vanilla chest picker; no custom screen is required. */
public final class TechniquePickerMenu extends ChestMenu {
	private static final int MAX_LORE_LINE_LENGTH = 40;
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
			ItemStack icon = new ItemStack(iconFor(technique));
			icon.set(DataComponents.CUSTOM_NAME, technique.name());
			List<Component> lore = new ArrayList<>();
			addHeading(lore, "OVERVIEW");
			addWrappedLore(lore, technique.shortDescription());
			addHeading(lore, "PASSIVE & DETAILS");
			addWrappedLore(lore, technique.description());
			if (!technique.abilities().isEmpty()) addHeading(lore, "ABILITIES");
			for (Ability ability : technique.abilities()) {
				addWrappedLore(lore, ability.name().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
				addWrappedLore(lore, ability.description().copy().withStyle(ChatFormatting.GRAY));
				addWrappedLore(lore, Component.literal("Cost: " + ability.cursedEnergyCost() + " CE  |  Cooldown: "
						+ formatCooldown(ability.cooldownTicks())).withStyle(ChatFormatting.DARK_GRAY));
			}
			addWrappedLore(lore, Component.literal("Maximum cursed energy: " + technique.maxCursedEnergy() + " CE")
					.withStyle(ChatFormatting.GOLD));
			lore.add(Component.literal("Click to choose").withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_GRAY));
			icon.set(DataComponents.LORE, new ItemLore(lore));
			container.setItem(slot, icon);
		}
		player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
				new TechniquePickerMenu(type, id, inventory, container, rows, techniques),
				Component.literal("Choose a Cursed Technique")));
	}

	private static Item iconFor(Technique technique) {
		return switch (technique.id().getPath()) {
			case "kasumi_miwa" -> Items.DIAMOND_SWORD;
			case "shoko_ieiri" -> Items.GOLDEN_APPLE;
			case "haruta_shigemo" -> Items.IRON_SWORD;
			case "hana_kurusu" -> Items.END_ROD;
			case "ranta_zenin" -> Items.ENDER_EYE;
			case "jiro_awasaka" -> Items.COMPARATOR;
			case "iori_hazenoki" -> Items.TNT;
			case "ryu_ishigori" -> Items.BEACON;
			case "maki_zenin" -> Items.NETHERITE_SWORD;
			case "takuma_ino" -> Items.TRIDENT;
			case "remi" -> Items.SPIDER_EYE;
			case "utahime_iori" -> Items.AMETHYST_SHARD;
			case "aoi_todo" -> Items.NOTE_BLOCK;
			case "satoru_gojo" -> Items.NETHER_STAR;
			case "toji_fushiguro" -> Items.IRON_AXE;
			case "hajime_kashimo" -> Items.COPPER_INGOT;
			case "hiromi_higuruma" -> Items.IRON_BARS;
			case "toge_inumaki" -> Items.PAPER;
			case "megumi_fushiguro" -> Items.ENDER_EYE;
			case "naoya_zenin" -> Items.CLOCK;
			case "choso" -> Items.REDSTONE;
			case "mahito" -> Items.ENDER_EYE;
			default -> technique.abilities().isEmpty() ? Items.ENCHANTED_BOOK : technique.abilities().getFirst().icon();
		};
	}

	private static void addHeading(List<Component> lore, String heading) {
		lore.add(Component.literal(heading).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
	}

	private static String formatCooldown(int ticks) {
		if (ticks <= 0) return "None";
		if (ticks % 20 == 0) return ticks / 20 + "s";
		return String.format(java.util.Locale.ROOT, "%.1fs", ticks / 20.0);
	}

	private static void addWrappedLore(List<Component> lore, Component text) {
		String value = text.getString().trim();
		if (value.isEmpty()) return;

		StringBuilder line = new StringBuilder();
		for (String word : value.split("\\s+")) {
			while (word.length() > MAX_LORE_LINE_LENGTH) {
				if (!line.isEmpty()) {
					lore.add(Component.literal(line.toString()).withStyle(text.getStyle()));
					line.setLength(0);
				}
				lore.add(Component.literal(word.substring(0, MAX_LORE_LINE_LENGTH)).withStyle(text.getStyle()));
				word = word.substring(MAX_LORE_LINE_LENGTH);
			}

			if (!line.isEmpty() && line.length() + 1 + word.length() > MAX_LORE_LINE_LENGTH) {
				lore.add(Component.literal(line.toString()).withStyle(text.getStyle()));
				line.setLength(0);
			}
			if (!line.isEmpty()) line.append(' ');
			line.append(word);
		}
		if (!line.isEmpty()) lore.add(Component.literal(line.toString()).withStyle(text.getStyle()));
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (!(player instanceof ServerPlayer serverPlayer) || input != ContainerInput.PICKUP || button != 0
				|| slot < 0 || slot >= techniques.size()) return;
		JJK.chooseTechnique(serverPlayer, techniques.get(slot).id().toString());
		serverPlayer.closeContainer();
	}
}
