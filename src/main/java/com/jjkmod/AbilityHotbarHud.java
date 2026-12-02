package com.jjkmod;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Minimal ability slots aligned with the vanilla hotbar. */
public final class AbilityHotbarHud {
	private static final int SLOT_SIZE = 22;
	private static final int SLOT_GAP = 3;
	private static String techniqueId = "";
	private static final int[] cooldowns = new int[3];
	private static int cursedEnergy;
	private static int maxCursedEnergy;
	private static int miracles;

	private AbilityHotbarHud() { }

	public static void setTechnique(String id) {
		techniqueId = id;
		java.util.Arrays.fill(cooldowns, 0);
		cursedEnergy = 0;
		maxCursedEnergy = 0;
		miracles = 0;
	}

	public static void setCursedEnergy(int current, int maximum) {
		maxCursedEnergy = Math.max(0, maximum);
		cursedEnergy = Math.max(0, Math.min(current, maxCursedEnergy));
	}

	public static void setMiracles(int count) {
		miracles = Math.max(0, Math.min(6, count));
	}

	public static void setCooldown(int slot, int ticks) {
		if (slot < 0 || slot >= cooldowns.length) return;
		cooldowns[slot] = Math.max(0, ticks);
	}

	public static void tick() {
		for (int i = 0; i < cooldowns.length; i++) {
			if (cooldowns[i] > 0) cooldowns[i]--;
		}
	}

	public static void clear() {
		techniqueId = "";
		java.util.Arrays.fill(cooldowns, 0);
		cursedEnergy = 0;
		maxCursedEnergy = 0;
		miracles = 0;
	}

	public static boolean isRyuTechnique() {
		return TechniqueRegistry.RYU_ISHIGORI.id().toString().equals(techniqueId);
	}

	public static boolean isChosoTechnique() {
		return TechniqueRegistry.CHOSO.id().toString().equals(techniqueId);
	}

	public static boolean isGojoTechnique() {
		return TechniqueRegistry.SATORU_GOJO.id().toString().equals(techniqueId);
	}

	public static boolean isTojiTechnique() {
		return TechniqueRegistry.TOJI_FUSHIGURO.id().toString().equals(techniqueId);
	}

	public static boolean isKashimoTechnique() {
		return TechniqueRegistry.HAJIME_KASHIMO.id().toString().equals(techniqueId);
	}

	public static void render(GuiGraphicsExtractor graphics) {
		Technique technique = TechniqueRegistry.find(Identifier.tryParse(techniqueId)).orElse(null);
		if (technique == null || technique.abilities().isEmpty()) return;
		List<Ability> abilities = technique.abilities().stream().limit(3).toList();
		int slotCount = abilities.size();
		int totalWidth = slotCount * SLOT_SIZE + (slotCount - 1) * SLOT_GAP;
		int x = graphics.guiWidth() / 2 + 97;
		x = Math.min(x, graphics.guiWidth() - totalWidth - 4);
		x = Math.max(4, x);
		int y = graphics.guiHeight() - SLOT_SIZE - 3;
		for (int i = 0; i < slotCount; i++) {
			drawSlot(graphics, abilities.get(i), i, x + i * (SLOT_SIZE + SLOT_GAP), y);
		}
		drawCursedEnergy(graphics);
		if (technique.id().equals(TechniqueRegistry.HARUTA_SHIGEMO.id())) drawMiracles(graphics);
	}

	private static void drawSlot(GuiGraphicsExtractor graphics, Ability ability, int slot, int x, int y) {
		graphics.fill(x + 1, y + 2, x + SLOT_SIZE + 1, y + SLOT_SIZE + 2, 0x70000000);
		graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF8B8B8B);
		graphics.fill(x + 2, y + 2, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF373737);
		graphics.fill(x + 3, y + 3, x + SLOT_SIZE - 3, y + SLOT_SIZE - 3, 0xFF1C1C1C);
		graphics.fakeItem(new ItemStack(ability.icon()), x + 3, y + 3);
		graphics.text(Minecraft.getInstance().font, JJKClient.abilityKeyLabel(slot), x + 3, y + 2, 0xFFE0E0E0);
		graphics.fill(x + 11, y + 14, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, 0xD0000000);
		graphics.text(Minecraft.getInstance().font, Component.literal(Integer.toString(ability.cursedEnergyCost())),
				x + 12, y + 13, 0xFFFFD84A);

		int remaining = cooldowns[slot];
		if (remaining > 0) {
			int duration = Math.max(1, ability.cooldownTicks());
			int shadeHeight = Math.max(1, Math.min(SLOT_SIZE - 6, Math.round((SLOT_SIZE - 6) * remaining / (float) duration)));
			graphics.fill(x + 3, y + SLOT_SIZE - 3 - shadeHeight, x + SLOT_SIZE - 3, y + SLOT_SIZE - 3, 0xB8000000);
			graphics.centeredText(Minecraft.getInstance().font,
					Component.literal(Integer.toString((remaining + 19) / 20)), x + SLOT_SIZE / 2, y + 7, 0xFFFFFFFF);
		}
	}

	private static void drawCursedEnergy(GuiGraphicsExtractor graphics) {
		if (maxCursedEnergy <= 0) return;
		int x = graphics.guiWidth() - 15;
		int height = 62;
		int y = graphics.guiHeight() - height - 4;
		graphics.centeredText(Minecraft.getInstance().font, Component.literal("CE"), x + 5, y - 18, 0xFFFFFFFF);
		graphics.centeredText(Minecraft.getInstance().font,
				Component.literal(cursedEnergy + "/" + maxCursedEnergy), x - 17, y - 9, 0xFFE0E0E0);
		graphics.fill(x - 1, y - 1, x + 11, y + height + 1, 0xFF8B8B8B);
		graphics.fill(x, y, x + 10, y + height, 0xFF252525);
		int fillHeight = Math.round(height * cursedEnergy / (float) maxCursedEnergy);
		if (fillHeight > 0) graphics.fill(x + 2, y + height - fillHeight, x + 8, y + height, 0xFF80C342);
	}

	private static void drawMiracles(GuiGraphicsExtractor graphics) {
		int x = graphics.guiWidth() - 40;
		int y = graphics.guiHeight() - 98;
		graphics.centeredText(Minecraft.getInstance().font,
				Component.literal("Miracles " + miracles + "/6"), x, y, 0xFFFFD75E);
	}
}
