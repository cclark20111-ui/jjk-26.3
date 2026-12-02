package com.jjkmod;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MahitoTechnique {
	private static final int FORM_DURATION_TICKS = 200;
	private static final int SOUL_TRANSFIGURATION_COOLDOWN_TICKS = 200;
	private static final Identifier MAX_HEALTH_REDUCTION_ID = JJK.id("mahito_soul_damage");
	private static final Identifier SCALE_MODIFIER_ID = JJK.id("mahito_height_shortened");
	private static final Identifier ATTACK_SPEED_MODIFIER_ID = JJK.id("mahito_form_attack_speed");
	private static final Identifier REACH_MODIFIER_ID = JJK.id("mahito_form_reach");
	private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<String> SELECTED_FORM =
			AttachmentRegistry.create(JJK.id("mahito_selected_form"),
					builder -> builder.persistent(Codec.STRING).initializer(() -> "wings").copyOnDeath());
	private static final Map<UUID, ActiveForm> ACTIVE_FORMS = new HashMap<>();
	private static final Map<UUID, Long> NEXT_FORM_HIT = new HashMap<>();
	private static final Map<UUID, SoulDamage> SOUL_DAMAGE = new HashMap<>();
	private static final Map<UUID, SavedName> SAVED_NAMES = new HashMap<>();

	public static final Technique TECHNIQUE = new Technique(
			JJK.id("mahito"), Component.literal("Mahito"),
			Component.literal("Perceive souls and reshape your own body for combat."),
			Component.literal("90 CE. Soul Perception reveals every player's health and hunger above their name. Idle Transfiguration gives each successful empty-hand hit a 20% chance to reduce the opponent's maximum health by one heart for 15 seconds. Soul Selection opens a GUI; clicking a form activates it for 10 seconds at its listed CE cost. Self-Transfiguration reapplies the chosen form for 10 CE and has a 10-second cooldown."),
			90,
			List.of(
					new Ability(JJK.id("soul_selection"), Component.literal("Soul Selection"),
							Component.literal("Choose and activate Wings (10 CE), Clubs (20 CE), Height Shorten (25 CE), Daggers (20 CE), or Whips (20 CE) for 10 seconds."),
							Items.ENDER_EYE, 0, 0, player -> true, Component.empty(),
							MahitoTechnique::openSelection, TechniqueVfx::mahitoTransfiguration, null),
					new Ability(JJK.id("self_transfiguration"), Component.literal("Self-Transfiguration"),
							Component.literal("Apply your selected form for 10 seconds. Costs 10 CE; 10-second cooldown."),
							Items.AMETHYST_SHARD, 10, SOUL_TRANSFIGURATION_COOLDOWN_TICKS,
							player -> true, Component.empty(), player -> { }, TechniqueVfx::mahitoTransfiguration, null)),
			player -> tickPassive(player, player.level().getServer().getTickCount()));

	private MahitoTechnique() { }

	private static void openSelection(ServerPlayer player) {
		MahitoSelectionMenu.open(player);
	}

	static void select(ServerPlayer player, Form form) {
		player.setAttached(SELECTED_FORM, form.id);
		player.sendSystemMessage(Component.literal("Selected soul form: " + form.displayName + "."), true);
	}

	static void selectAndActivate(ServerPlayer player, Form form) {
		select(player, form);
		activateSelected(player, false);
	}

	static boolean selfTransfiguration(ServerPlayer player) {
		return activateSelected(player, true);
	}

	static boolean activateSelected(ServerPlayer player, boolean selfTransfiguration) {
		if (!isMahito(player) || JJK.isTechniqueDisabled(player)) return false;
		Form form = selected(player);
		long now = player.level().getServer().getTickCount();
		if (selfTransfiguration) {
			int remaining = JJK.cooldownRemaining(player, JJK.id("self_transfiguration"));
			if (remaining > 0) {
				player.sendSystemMessage(Component.literal("Self-Transfiguration is still recharging."), true);
				return false;
			}
		}
		int cost = selfTransfiguration ? 10 : form.cost;
		int energy = player.getAttachedOrCreate(JJK.CURSED_ENERGY);
		if (energy < cost) {
			player.sendSystemMessage(Component.literal("Not enough CE: " + form.displayName + " needs "
					+ cost + ", you have " + energy + "."), true);
			return false;
		}
		JJK.setCursedEnergy(player, energy - cost, TECHNIQUE.maxCursedEnergy());
		applyForm(player, form, now);
		if (selfTransfiguration) {
			JJK.setCustomCooldown(player, JJK.id("self_transfiguration"), 1, SOUL_TRANSFIGURATION_COOLDOWN_TICKS);
		}
		player.sendSystemMessage(Component.literal(form.displayName + " active for 10 seconds."), true);
		TechniqueVfx.mahitoTransfiguration(player);
		return true;
	}

	private static void applyForm(ServerPlayer player, Form form, long now) {
		clearForm(player);
		NEXT_FORM_HIT.remove(player.getUUID());
		ActiveForm active = new ActiveForm(form, now + FORM_DURATION_TICKS, player.getAbilities().mayfly,
				player.getAbilities().flying);
		ACTIVE_FORMS.put(player.getUUID(), active);
		AttributeInstance attackSpeed = player.getAttribute(Attributes.ATTACK_SPEED);
		AttributeInstance reach = player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
		switch (form) {
			case WINGS -> {
				player.getAbilities().mayfly = true;
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
			}
			case CLUBS -> {
				if (attackSpeed != null) attackSpeed.addTransientModifier(new AttributeModifier(
						ATTACK_SPEED_MODIFIER_ID, -0.6667, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
			case HEIGHT_SHORTEN -> {
				AttributeInstance scale = player.getAttribute(Attributes.SCALE);
				if (scale != null) scale.addTransientModifier(new AttributeModifier(
						SCALE_MODIFIER_ID, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
			case DAGGERS -> {
				if (attackSpeed != null) attackSpeed.addTransientModifier(new AttributeModifier(
						ATTACK_SPEED_MODIFIER_ID, 0.667, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				if (reach != null) reach.addTransientModifier(new AttributeModifier(
						REACH_MODIFIER_ID, -1.0, AttributeModifier.Operation.ADD_VALUE));
			}
			case WHIPS -> {
				if (attackSpeed != null) attackSpeed.addTransientModifier(new AttributeModifier(
						ATTACK_SPEED_MODIFIER_ID, -0.75, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				if (reach != null) reach.addTransientModifier(new AttributeModifier(
						REACH_MODIFIER_ID, 2.0, AttributeModifier.Operation.ADD_VALUE));
			}
		}
	}

	private static void tickPassive(ServerPlayer player, long tick) {
		if (!isMahito(player) || JJK.isTechniqueDisabled(player)) {
			clearForm(player);
			return;
		}
		ActiveForm active = ACTIVE_FORMS.get(player.getUUID());
		if (active != null && tick >= active.expiresAt()) clearForm(player);
	}

	public static void tickServer(MinecraftServer server, long tick) {
		boolean enabled = server.getPlayerList().getPlayers().stream().anyMatch(MahitoTechnique::isMahito);
		if (enabled && tick % 20L == 0L) updateSoulPerception(server);
		if (!enabled && !SAVED_NAMES.isEmpty()) restoreNames(server);

		Iterator<Map.Entry<UUID, SoulDamage>> iterator = SOUL_DAMAGE.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			SoulDamage damage = entry.getValue();
			if (tick < damage.expiresAt() && damage.target().isAlive()) continue;
			AttributeInstance maximumHealth = damage.target().getAttribute(Attributes.MAX_HEALTH);
			if (maximumHealth != null) maximumHealth.removeModifier(MAX_HEALTH_REDUCTION_ID);
			if (damage.target().isAlive() && maximumHealth != null) {
				damage.target().setHealth(Math.min(damage.target().getHealth(), (float) maximumHealth.getValue()));
			}
			iterator.remove();
		}

		Iterator<Map.Entry<UUID, ActiveForm>> forms = ACTIVE_FORMS.entrySet().iterator();
		while (forms.hasNext()) {
			var entry = forms.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				forms.remove();
				continue;
			}
			if (tick < entry.getValue().expiresAt() && isMahito(player) && !JJK.isTechniqueDisabled(player)) continue;
			removeFormModifiers(player);
			restoreFlight(player, entry.getValue());
			forms.remove();
		}
	}

	private static void updateSoulPerception(MinecraftServer server) {
		if (server.getPlayerList().getPlayers().stream().noneMatch(MahitoTechnique::isMahito)) {
			restoreNames(server);
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			SAVED_NAMES.computeIfAbsent(id,
					ignored -> new SavedName(player.getCustomName(), player.isCustomNameVisible()));
			int hunger = player.getFoodData().getFoodLevel();
			int health = Math.max(0, (int) Math.ceil(player.getHealth()));
			int maxHealth = Math.max(1, (int) Math.ceil(player.getMaxHealth()));
			player.setCustomName(Component.literal(player.getName().getString() + "  HP " + health + "/" + maxHealth
					+ "  Food " + hunger + "/20"));
			player.setCustomNameVisible(true);
		}
	}

	private static void restoreNames(MinecraftServer server) {
		for (Map.Entry<UUID, SavedName> entry : SAVED_NAMES.entrySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) continue;
			player.setCustomName(entry.getValue().name());
			player.setCustomNameVisible(entry.getValue().visible());
		}
		SAVED_NAMES.clear();
	}

	private static void clearForm(ServerPlayer player) {
		ActiveForm active = ACTIVE_FORMS.remove(player.getUUID());
		if (active == null) return;
		removeFormModifiers(player);
		restoreFlight(player, active);
	}

	private static void removeFormModifiers(ServerPlayer player) {
		for (var attribute : List.of(Attributes.ATTACK_SPEED, Attributes.ENTITY_INTERACTION_RANGE,
				Attributes.SCALE)) {
			AttributeInstance instance = player.getAttribute(attribute);
			if (instance == null) continue;
			instance.removeModifier(ATTACK_SPEED_MODIFIER_ID);
			instance.removeModifier(REACH_MODIFIER_ID);
			instance.removeModifier(SCALE_MODIFIER_ID);
		}
	}

	private static void restoreFlight(ServerPlayer player, ActiveForm active) {
		if (active.form() != Form.WINGS) return;
		player.getAbilities().mayfly = active.hadMayfly();
		player.getAbilities().flying = active.hadMayfly() && active.wasFlying();
		player.onUpdateAbilities();
	}

	static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0.0f || !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isMahito(attacker) || victim == attacker) return;
		ActiveForm form = ACTIVE_FORMS.get(attacker.getUUID());
		long tick = attacker.level().getServer().getTickCount();
		if (form != null && form.form() != Form.WINGS && form.form() != Form.HEIGHT_SHORTEN) {
			long readyAt = NEXT_FORM_HIT.getOrDefault(attacker.getUUID(), 0L);
			if (tick >= readyAt) {
				int delay = form.form() == Form.CLUBS ? 15 : form.form() == Form.DAGGERS ? 3 : 20;
				NEXT_FORM_HIT.put(attacker.getUUID(), tick + delay);
			}
		}
		if (form == null && attacker.getMainHandItem().isEmpty() && attacker.getOffhandItem().isEmpty()
				&& attacker.getRandom().nextFloat() < 0.2f) reduceSoul(victim, tick);
	}

	static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0.0f || APPLYING_FORM_DAMAGE.get() == victim
				|| !(source.getEntity() instanceof ServerPlayer attacker)
				|| source.getDirectEntity() != attacker || !isMahito(attacker) || victim == attacker) return true;
		ActiveForm form = ACTIVE_FORMS.get(attacker.getUUID());
		if (form == null || form.form() == Form.WINGS || form.form() == Form.HEIGHT_SHORTEN) return true;
		long tick = attacker.level().getServer().getTickCount();
		if (tick < NEXT_FORM_HIT.getOrDefault(attacker.getUUID(), 0L)) return false;
		float damage = switch (form.form()) {
			case CLUBS -> 5.0f;
			case DAGGERS -> 3.0f;
			case WHIPS -> 6.0f;
			default -> amount;
		};
		LivingEntity previous = APPLYING_FORM_DAMAGE.get();
		APPLYING_FORM_DAMAGE.set(victim);
		try {
			boolean success = victim.hurtServer((ServerLevel) victim.level(), source, damage);
			if (success) {
				int delay = form.form() == Form.CLUBS ? 15 : form.form() == Form.DAGGERS ? 3 : 20;
				NEXT_FORM_HIT.put(attacker.getUUID(), tick + delay);
				if (form.form() == Form.CLUBS) {
					Vec3 away = victim.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
					if (away.lengthSqr() > 0.0001) victim.setDeltaMovement(victim.getDeltaMovement().add(
							away.normalize().scale(0.35)));
				}
			}
		} finally {
			if (previous == null) APPLYING_FORM_DAMAGE.remove();
			else APPLYING_FORM_DAMAGE.set(previous);
		}
		return false;
	}

	private static final ThreadLocal<LivingEntity> APPLYING_FORM_DAMAGE = new ThreadLocal<>();

	private static void reduceSoul(LivingEntity victim, long tick) {
		AttributeInstance maximumHealth = victim.getAttribute(Attributes.MAX_HEALTH);
		if (maximumHealth == null) return;
		maximumHealth.removeModifier(MAX_HEALTH_REDUCTION_ID);
		maximumHealth.addTransientModifier(new AttributeModifier(MAX_HEALTH_REDUCTION_ID, -2.0,
				AttributeModifier.Operation.ADD_VALUE));
		victim.setHealth(Math.min(victim.getHealth(), (float) maximumHealth.getValue()));
		SOUL_DAMAGE.put(victim.getUUID(), new SoulDamage(victim, tick + 300L));
	}

	static void clear(ServerPlayer player) {
		clearForm(player);
		NEXT_FORM_HIT.remove(player.getUUID());
	}

	private static Form selected(ServerPlayer player) {
		String id = player.getAttachedOrCreate(SELECTED_FORM);
		for (Form form : Form.values()) if (form.id.equals(id)) return form;
		return Form.WINGS;
	}

	private static boolean isMahito(ServerPlayer player) {
		return player.isAlive() && TECHNIQUE.id().toString().equals(player.getAttachedOrCreate(JJK.TECHNIQUE))
				&& !JJK.isTechniqueDisabled(player);
	}

	enum Form {
		WINGS("wings", "Wings", 10),
		CLUBS("clubs", "Clubs", 20),
		HEIGHT_SHORTEN("height_shorten", "Height Shorten", 25),
		DAGGERS("daggers", "Daggers", 20),
		WHIPS("whips", "Whips", 20);

		final String id;
		final String displayName;
		final int cost;

		Form(String id, String displayName, int cost) {
			this.id = id;
			this.displayName = displayName;
			this.cost = cost;
		}
	}

	private record ActiveForm(Form form, long expiresAt, boolean hadMayfly, boolean wasFlying) { }
	private record SoulDamage(LivingEntity target, long expiresAt) { }
	private record SavedName(Component name, boolean visible) { }
}
