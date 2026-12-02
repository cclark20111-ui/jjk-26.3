package com.jjkmod;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class JJK implements ModInitializer {
	public static final String MOD_ID = "jjk";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Identifier LEGACY_TEST_TECHNIQUE = id("test_technique");

	public static final CustomPacketPayload.Type<UseAbilityPayload> USE_ABILITY_TYPE = type("use_ability");
	public static final CustomPacketPayload.Type<TechniqueStatePayload> TECHNIQUE_STATE_TYPE = type("technique_state");
	public static final CustomPacketPayload.Type<CooldownPayload> COOLDOWN_TYPE = type("ability_cooldown");
	public static final CustomPacketPayload.Type<CursedEnergyPayload> CURSED_ENERGY_TYPE = type("cursed_energy");
	public static final CustomPacketPayload.Type<MiracleStatePayload> MIRACLE_STATE_TYPE = type("miracle_state");
	public static final int ABILITY_INPUT_CLICK = 0;
	public static final int ABILITY_INPUT_PRESS = 1;
	public static final int ABILITY_INPUT_RELEASE = 2;

	public static final StreamCodec<RegistryFriendlyByteBuf, UseAbilityPayload> USE_ABILITY_CODEC =
			StreamCodec.of((buf, payload) -> { buf.writeVarInt(payload.slot()); buf.writeVarInt(payload.input()); },
					buf -> new UseAbilityPayload(buf.readVarInt(), buf.readVarInt()));
	public static final StreamCodec<RegistryFriendlyByteBuf, TechniqueStatePayload> TECHNIQUE_STATE_CODEC =
			StreamCodec.of((buf, payload) -> buf.writeUtf(payload.techniqueId(), 64), buf -> new TechniqueStatePayload(buf.readUtf(64)));
	public static final StreamCodec<RegistryFriendlyByteBuf, CooldownPayload> COOLDOWN_CODEC =
			StreamCodec.of((buf, payload) -> { buf.writeVarInt(payload.slot()); buf.writeVarInt(payload.remainingTicks()); },
					buf -> new CooldownPayload(buf.readVarInt(), buf.readVarInt()));
	public static final StreamCodec<RegistryFriendlyByteBuf, CursedEnergyPayload> CURSED_ENERGY_CODEC =
			StreamCodec.of((buf, payload) -> { buf.writeVarInt(payload.current()); buf.writeVarInt(payload.maximum()); },
					buf -> new CursedEnergyPayload(buf.readVarInt(), buf.readVarInt()));
	public static final StreamCodec<RegistryFriendlyByteBuf, MiracleStatePayload> MIRACLE_STATE_CODEC =
			StreamCodec.of((buf, payload) -> buf.writeVarInt(payload.count()),
					buf -> new MiracleStatePayload(buf.readVarInt()));

	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<String> TECHNIQUE = AttachmentRegistry.create(
			id("technique"), builder -> builder.persistent(Codec.STRING).initializer(() -> "").copyOnDeath());
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Integer> CURSED_ENERGY = AttachmentRegistry.create(
			id("cursed_energy"), builder -> builder.persistent(Codec.INT).initializer(() -> -1).copyOnDeath());
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Integer> MIRACLES = AttachmentRegistry.create(
			id("miracles"), builder -> builder.persistent(Codec.INT).initializer(() -> 0).copyOnDeath());
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> MIRACLE_READY_AT_MS = AttachmentRegistry.create(
			id("miracle_ready_at_ms"), builder -> builder.persistent(Codec.LONG).initializer(() -> 0L).copyOnDeath());
	public static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> TECHNIQUE_DISABLED_UNTIL_MS = AttachmentRegistry.create(
			id("technique_disabled_until_ms"), builder -> builder.persistent(Codec.LONG).initializer(() -> 0L).copyOnDeath());

	private static final Map<UUID, Map<String, Long>> COOLDOWNS = new HashMap<>();
	private static final Map<UUID, SimpleDomain> SIMPLE_DOMAINS = new HashMap<>();
	private static final Map<UUID, Long> MASS_TREATMENTS = new HashMap<>();
	private static final Map<UUID, String> ACTIVE_MODES = new HashMap<>();
	private static final Map<UUID, Long> MIRACLE_PENDING = new HashMap<>();
	private static final Map<UUID, Long> MIRACLE_INVULNERABILITY = new HashMap<>();
	private static final Map<UUID, Long> INTERCEPTIONS = new HashMap<>();
	private static final Map<UUID, ThrownSwordState> THROWN_SWORDS = new HashMap<>();
	private static final Map<UUID, String> HANA_PENDING_ABILITIES = new HashMap<>();
	private static final Map<UUID, JacobsLadderLift> JACOBS_LADDER_LIFTS = new HashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_DOMAIN_COUNTER = ThreadLocal.withInitial(() -> false);
	private static final ThreadLocal<Boolean> APPLYING_SNEAK_BONUS = ThreadLocal.withInitial(() -> false);
	private static final Identifier HARUTA_SWORD_MODEL = id("haruta_sword");
	private static final String ORIGINAL_SWORD_MODEL_KEY = "jjk:haruta_original_item_model";

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().register(USE_ABILITY_TYPE, USE_ABILITY_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TECHNIQUE_STATE_TYPE, TECHNIQUE_STATE_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(COOLDOWN_TYPE, COOLDOWN_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CURSED_ENERGY_TYPE, CURSED_ENERGY_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MIRACLE_STATE_TYPE, MIRACLE_STATE_CODEC);

		ServerPlayNetworking.registerGlobalReceiver(USE_ABILITY_TYPE, (payload, context) ->
				context.server().execute(() -> handleAbilityInput(context.player(), payload)));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			migrateAndInitializePlayer(handler.player);
			syncPlayerState(handler.player);
			if (handler.player.getAttachedOrCreate(TECHNIQUE).isEmpty()) openPicker(handler.player);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID playerId = handler.player.getUUID();
			RantaZeninTechnique.clear(handler.player);
			JiroAwasakaTechnique.clear(handler.player);
			IoriHazenokiTechnique.clear(handler.player);
			RyuIshigoriTechnique.clear(handler.player);
			MakiZeninTechnique.clear(handler.player);
			InoTakumaTechnique.clear(handler.player);
			UtahimeIoriTechnique.disconnect(handler.player);
			AoiTodoTechnique.clear(handler.player);
			SatoruGojoTechnique.clear(handler.player);
			TojiFushiguroTechnique.clear(handler.player);
			HajimeKashimoTechnique.clear(handler.player);
			HiromiHigurumaTechnique.disconnect(handler.player);
			TogeInumakiTechnique.clear(handler.player);
			MegumiFushiguroTechnique.clear(handler.player);
			NaoyaZeninTechnique.clear(handler.player);
			ChosoTechnique.clear(handler.player);
			MahitoTechnique.clear(handler.player);
			DragonBoneKatana.clear(handler.player);
			SIMPLE_DOMAINS.remove(playerId);
			MASS_TREATMENTS.remove(playerId);
			ACTIVE_MODES.remove(playerId);
			MIRACLE_PENDING.remove(playerId);
			MIRACLE_INVULNERABILITY.remove(playerId);
			INTERCEPTIONS.remove(playerId);
			HANA_PENDING_ABILITIES.remove(playerId);
			JACOBS_LADDER_LIFTS.remove(playerId);
			returnThrownSword(handler.player);
		});
		ServerTickEvents.END_SERVER_TICK.register(JJK::tickServer);
		ServerTickEvents.START_LEVEL_TICK.register(JJK::deflectProjectiles);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			HiromiHigurumaTechnique.serverStopping(server);
			MegumiFushiguroTechnique.serverStopping();
			for (UUID playerId : List.copyOf(THROWN_SWORDS.keySet())) {
				ServerPlayer player = server.getPlayerList().getPlayer(playerId);
				if (player != null) returnThrownSword(player);
			}
			HANA_PENDING_ABILITIES.clear();
			JACOBS_LADDER_LIFTS.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(JJK::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(IoriHazenokiTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(MakiZeninTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(InoTakumaTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(RemiTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(AoiTodoTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(SatoruGojoTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(TojiFushiguroTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(HajimeKashimoTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(TogeInumakiTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(NaoyaZeninTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(ChosoTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(MahitoTechnique::allowDamage);
		ServerLivingEntityEvents.ALLOW_DEATH.register(IoriHazenokiTechnique::preventBlastDeath);
		ServerLivingEntityEvents.ALLOW_DEATH.register(JiroAwasakaTechnique::preventLethalInvertedDamage);
		ServerLivingEntityEvents.ALLOW_DEATH.register(JJK::preventMiracleDeath);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(JJK::applyHanaHitAbility);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(JJK::applySneakAttack);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(RantaZeninTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(JiroAwasakaTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(IoriHazenokiTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(RyuIshigoriTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(InoTakumaTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(UtahimeIoriTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(SatoruGojoTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(HajimeKashimoTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(HiromiHigurumaTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(TogeInumakiTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(NaoyaZeninTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(MahitoTechnique::afterDamage);
		ServerLivingEntityEvents.AFTER_DEATH.register(HajimeKashimoTechnique::afterDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(HiromiHigurumaTechnique::afterDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register(TogeInumakiTechnique::afterDeath);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				NaoyaZeninTechnique.clear(player);
				ChosoTechnique.clear(player);
				MahitoTechnique.clear(player);
			}
		});
		IoriHazenokiTechnique.register();
		DragonBoneKatana.register();
		TojiFushiguroTechnique.register();
		TogeInumakiTechnique.register();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("jjk")
						.then(Commands.literal("gui").executes(context -> { openPicker(context.getSource().getPlayerOrException()); return 1; }))
						.then(Commands.literal("technique").executes(context -> { openPicker(context.getSource().getPlayerOrException()); return 1; })
								.then(Commands.literal("list").executes(context -> { openPicker(context.getSource().getPlayerOrException()); return 1; }))
								.then(Commands.literal("reset").executes(context -> {
									ServerPlayer player = context.getSource().getPlayerOrException();
									player.setAttached(TECHNIQUE, "");
									player.setAttached(CURSED_ENERGY, -1);
								RantaZeninTechnique.clear(player);
								JiroAwasakaTechnique.clear(player);
									IoriHazenokiTechnique.clear(player);
									RyuIshigoriTechnique.clear(player);
									MegumiFushiguroTechnique.clear(player);
									NaoyaZeninTechnique.clear(player);
									ChosoTechnique.clear(player);
									MahitoTechnique.clear(player);
									SIMPLE_DOMAINS.remove(player.getUUID());
									MASS_TREATMENTS.remove(player.getUUID());
									ACTIVE_MODES.remove(player.getUUID());
									MIRACLE_PENDING.remove(player.getUUID());
									INTERCEPTIONS.remove(player.getUUID());
									HANA_PENDING_ABILITIES.remove(player.getUUID());
									syncPlayerState(player);
									openPicker(player);
									return 1;
								}))
								.then(Commands.literal("choose").then(Commands.argument("id", StringArgumentType.word()).executes(context ->
										chooseTechnique(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "id")) ? 1 : 0))))
						.then(Commands.literal("ability").executes(context -> activateAbility(context.getSource().getPlayerOrException(), 0) ? 1 : 0)
								.then(Commands.argument("slot", IntegerArgumentType.integer(1, 3)).executes(context ->
									activateAbility(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "slot") - 1) ? 1 : 0)))));
	}

	private static void migrateAndInitializePlayer(ServerPlayer player) {
		String storedId = player.getAttachedOrCreate(TECHNIQUE);
		if (LEGACY_TEST_TECHNIQUE.toString().equals(storedId)) {
			storedId = TechniqueRegistry.KASUMI_MIWA.id().toString();
			player.setAttached(TECHNIQUE, storedId);
		} else if (!storedId.isEmpty() && TechniqueRegistry.find(Identifier.tryParse(storedId)).isEmpty()) {
			storedId = "";
			player.setAttached(TECHNIQUE, "");
			player.setAttached(CURSED_ENERGY, -1);
		}

		var technique = TechniqueRegistry.find(Identifier.tryParse(storedId));
		if (technique.isPresent()) {
			int maximum = technique.orElseThrow().maxCursedEnergy();
			int energy = player.getAttachedOrCreate(CURSED_ENERGY);
			if (energy < 0) energy = maximum;
			player.setAttached(CURSED_ENERGY, Math.min(energy, maximum));
		}
		player.setAttached(MIRACLES, Math.max(0, Math.min(6, player.getAttachedOrCreate(MIRACLES))));
		if (isTechniqueDisabled(player)) player.setAttached(CURSED_ENERGY, 0);
	}

	private static void tickServer(MinecraftServer server) {
		long tick = server.getTickCount();
		TogeInumakiTechnique.tickServer(server, tick);
		MegumiFushiguroTechnique.tickServer(server, tick);
		NaoyaZeninTechnique.tickServer(server, tick);
		ChosoTechnique.tickServer(server, tick);
		MahitoTechnique.tickServer(server, tick);
		HiromiHigurumaTechnique.tickServer(server, tick);
		TojiFushiguroTechnique.tickServer(server, tick);
		UtahimeIoriTechnique.tickServer(server, tick);
		COOLDOWNS.values().forEach(cooldowns -> cooldowns.entrySet().removeIf(entry -> entry.getValue() <= tick));
		COOLDOWNS.entrySet().removeIf(entry -> entry.getValue().isEmpty());
		ACTIVE_MODES.entrySet().removeIf(entry -> {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) return true;
			return currentTechnique(player).stream().flatMap(technique -> technique.abilities().stream())
					.noneMatch(ability -> ability.id().toString().equals(entry.getValue()) && ability.repeatAction() != null);
		});
		MASS_TREATMENTS.entrySet().removeIf(entry -> {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			return player == null || !player.isAlive() || entry.getValue() <= tick
					|| currentTechnique(player).filter(technique -> technique.id().equals(TechniqueRegistry.SHOKO_IEIRI.id())).isEmpty();
		});
		MIRACLE_INVULNERABILITY.entrySet().removeIf(entry -> entry.getValue() <= tick
				|| server.getPlayerList().getPlayer(entry.getKey()) == null);
		INTERCEPTIONS.entrySet().removeIf(entry -> {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			return player == null || !player.isAlive() || entry.getValue() <= tick
					|| !isHaruta(player) || !HarutaShigemoTechnique.holdingSword(player);
		});
		HANA_PENDING_ABILITIES.entrySet().removeIf(entry -> {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			return player == null || !player.isAlive() || !HanaKurusuTechnique.isHana(player);
		});

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			var technique = currentTechnique(player);
			boolean techniqueDisabled = isTechniqueDisabled(player);
			updateHarutaSwordAppearance(player, !techniqueDisabled
					&& technique.filter(value -> value.id().equals(TechniqueRegistry.HARUTA_SHIGEMO.id())).isPresent());
			if (technique.isEmpty()) continue;

			if (!techniqueDisabled) {
				technique.orElseThrow().passive().accept(player);
				int regenerationInterval = technique.orElseThrow().id().equals(RyuIshigoriTechnique.TECHNIQUE.id())
						? RyuIshigoriTechnique.regenerationInterval(player) : 20;
				if (tick > 0 && tick % regenerationInterval == 0) regenerateCursedEnergy(player, technique.orElseThrow());
				maintainDomain(player, tick);
				if (MASS_TREATMENTS.containsKey(player.getUUID())) ShokoIeiriTechnique.tickMassTreatment(player);
			} else if (technique.orElseThrow().id().equals(IoriHazenokiTechnique.TECHNIQUE.id())) {
				IoriHazenokiTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(InoTakumaTechnique.TECHNIQUE.id())) {
				InoTakumaTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(UtahimeIoriTechnique.TECHNIQUE.id())) {
				UtahimeIoriTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(AoiTodoTechnique.TECHNIQUE.id())) {
				AoiTodoTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(SatoruGojoTechnique.TECHNIQUE.id())) {
				SatoruGojoTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(TojiFushiguroTechnique.TECHNIQUE.id())) {
				TojiFushiguroTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(HajimeKashimoTechnique.TECHNIQUE.id())) {
				HajimeKashimoTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(HiromiHigurumaTechnique.TECHNIQUE.id())) {
				HiromiHigurumaTechnique.clear(player);
			} else if (technique.orElseThrow().id().equals(TogeInumakiTechnique.TECHNIQUE.id())) {
				TogeInumakiTechnique.clear(player);
			}
		}

		Iterator<Map.Entry<UUID, SimpleDomain>> iterator = SIMPLE_DOMAINS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			if (owner == null || !isValidDomain(owner, entry.getValue())) {
				iterator.remove();
				if (owner != null) owner.sendSystemMessage(Component.literal("Simple Domain ended."), true);
			}
		}
		tickThrownSwords(server, tick);
		tickJacobsLadderLifts(tick);
		InoTakumaTechnique.tickMissiles(server);
		IoriHazenokiTechnique.tickThrownSnowballs(server);
		SatoruGojoTechnique.tickServer(server);
	}

	private static void regenerateCursedEnergy(ServerPlayer player, Technique technique) {
		if (isTechniqueDisabled(player) || InoTakumaTechnique.shouldSuspendRegeneration(player)
				|| technique.id().equals(SatoruGojoTechnique.TECHNIQUE.id())) return;
		int current = player.getAttachedOrCreate(CURSED_ENERGY);
		if (current < technique.maxCursedEnergy()) {
			int amount = 1 + UtahimeIoriTechnique.extraRegeneration(player);
			setCursedEnergy(player, current + amount, technique.maxCursedEnergy());
		}
	}

	static boolean isHaruta(ServerPlayer player) {
		return currentTechnique(player).filter(technique -> technique.id().equals(TechniqueRegistry.HARUTA_SHIGEMO.id())).isPresent();
	}

	static boolean hasThrownSword(ServerPlayer player) {
		return THROWN_SWORDS.containsKey(player.getUUID());
	}

	static void tickMiracleAccumulation(ServerPlayer player, int tick) {
		UUID playerId = player.getUUID();
		int miracles = Math.max(0, Math.min(6, player.getAttachedOrCreate(MIRACLES)));
		if (miracles >= 6 || System.currentTimeMillis() < player.getAttachedOrCreate(MIRACLE_READY_AT_MS)) {
			MIRACLE_PENDING.remove(playerId);
			return;
		}
		Long claimAt = MIRACLE_PENDING.get(playerId);
		if (claimAt == null) {
			if (player.getHealth() < 4.0f) MIRACLE_PENDING.put(playerId, (long) tick + 200L);
			return;
		}
		if (tick < claimAt) return;
		MIRACLE_PENDING.remove(playerId);
		if (!player.isAlive()) return;

		setMiracles(player, miracles + 1);
		player.setAttached(MIRACLE_READY_AT_MS, System.currentTimeMillis() + 120_000L);
		player.sendSystemMessage(Component.literal("Miracle gained: " + (miracles + 1) + "/6."), true);
		TechniqueVfx.miracleGained(player);
	}

	private static void setMiracles(ServerPlayer player, int count) {
		int clamped = Math.max(0, Math.min(6, count));
		if (player.getAttachedOrCreate(MIRACLES) == clamped) return;
		player.setAttached(MIRACLES, clamped);
		syncMiracles(player);
	}

	private static boolean isSword(ItemStack stack) {
		return !stack.isEmpty() && stack.is(holder -> holder.is(ItemTags.SWORDS));
	}

	private static void updateHarutaSwordAppearance(ServerPlayer player, boolean harutaActive) {
		ItemStack mainHand = player.getMainHandItem();
		ItemStack offHand = player.getOffhandItem();
		var inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) continue;
			Identifier currentModel = stack.get(DataComponents.ITEM_MODEL);
			boolean held = stack == mainHand || stack == offHand;
			if (harutaActive && held && isSword(stack)) {
				if (!HARUTA_SWORD_MODEL.equals(currentModel)) {
					CustomData existing = stack.get(DataComponents.CUSTOM_DATA);
					CompoundTag customTag = existing == null ? new CompoundTag() : existing.copyTag();
					if (!customTag.contains(ORIGINAL_SWORD_MODEL_KEY)) {
						customTag.putString(ORIGINAL_SWORD_MODEL_KEY, currentModel == null ? "" : currentModel.toString());
						stack.set(DataComponents.CUSTOM_DATA, CustomData.of(customTag));
					}
					stack.set(DataComponents.ITEM_MODEL, HARUTA_SWORD_MODEL);
				}
			} else if (HARUTA_SWORD_MODEL.equals(currentModel)) {
				restoreSwordModel(stack);
			}
		}
	}

	private static void restoreSwordModel(ItemStack stack) {
		CustomData existing = stack.get(DataComponents.CUSTOM_DATA);
		if (existing == null || !existing.copyTag().contains(ORIGINAL_SWORD_MODEL_KEY)) {
			stack.set(DataComponents.ITEM_MODEL, defaultItemModel(stack));
			return;
		}
		CompoundTag customTag = existing.copyTag();
		String original = customTag.getStringOr(ORIGINAL_SWORD_MODEL_KEY, "");
		customTag.remove(ORIGINAL_SWORD_MODEL_KEY);
		Identifier originalModel = original.isEmpty() ? null : Identifier.tryParse(original);
		if (originalModel == null) stack.remove(DataComponents.ITEM_MODEL);
		else stack.set(DataComponents.ITEM_MODEL, originalModel);
		if (customTag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
		else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(customTag));
	}

	private static Identifier defaultItemModel(ItemStack stack) {
		Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return Identifier.fromNamespaceAndPath(itemId.getNamespace(), "item/" + itemId.getPath());
	}

	static void startTrickShot(ServerPlayer player) {
		ItemStack hand = player.getMainHandItem();
		if (!isSword(hand) || THROWN_SWORDS.containsKey(player.getUUID())) return;
		double meleeDamage = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		ItemStack sword = hand.copy();
		hand.shrink(1);
		ServerLevel level = player.level();
		Vec3 direction = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition().add(direction.scale(0.6));
		ItemEntity thrown = new ItemEntity(level, origin.x, origin.y, origin.z, sword.copy());
		thrown.setNoGravity(true);
		thrown.setNeverPickUp();
		thrown.setDeltaMovement(direction.scale(0.9));
		level.addFreshEntity(thrown);
		long returnAt = (long) level.getServer().getTickCount() + 100L;
		THROWN_SWORDS.put(player.getUUID(), new ThrownSwordState(level, thrown, sword, origin, direction,
				meleeDamage * 0.75 + 2.0, returnAt));
		player.sendSystemMessage(Component.literal("Trick Shot! Your sword returns in 5 seconds."), true);
	}

	static void startInterception(ServerPlayer player) {
		long expiresAt = (long) player.level().getServer().getTickCount() + 80L;
		INTERCEPTIONS.put(player.getUUID(), expiresAt);
		player.sendSystemMessage(Component.literal("Interception active for 4 seconds. Keep holding your sword."), true);
	}

	static boolean chooseTechnique(ServerPlayer player, String rawId) {
		Identifier techniqueId = Identifier.tryParse(rawId);
		var technique = TechniqueRegistry.find(techniqueId);
		if (technique.isEmpty()) {
			player.sendSystemMessage(Component.literal("Unknown technique: " + rawId));
			return false;
		}
		player.setAttached(TECHNIQUE, techniqueId.toString());
		MegumiFushiguroTechnique.clear(player);
		MahitoTechnique.clear(player);
		RantaZeninTechnique.clear(player);
		JiroAwasakaTechnique.clear(player);
		IoriHazenokiTechnique.clear(player);
		RyuIshigoriTechnique.clear(player);
		MakiZeninTechnique.clear(player);
		InoTakumaTechnique.clear(player);
		UtahimeIoriTechnique.clear(player);
		AoiTodoTechnique.clear(player);
		SatoruGojoTechnique.clear(player);
		TojiFushiguroTechnique.clear(player);
		HajimeKashimoTechnique.clear(player);
		HiromiHigurumaTechnique.clear(player);
		TogeInumakiTechnique.clear(player);
		player.setAttached(CURSED_ENERGY, isTechniqueDisabled(player) ? 0 : technique.orElseThrow().maxCursedEnergy());
		SIMPLE_DOMAINS.remove(player.getUUID());
		MASS_TREATMENTS.remove(player.getUUID());
		ACTIVE_MODES.remove(player.getUUID());
		MIRACLE_PENDING.remove(player.getUUID());
		INTERCEPTIONS.remove(player.getUUID());
		HANA_PENDING_ABILITIES.remove(player.getUUID());
		syncPlayerState(player);
		player.sendSystemMessage(Component.literal("Technique chosen: " + technique.orElseThrow().name().getString()));
		return true;
	}

	private static boolean activateAbility(ServerPlayer player, int slot) {
		var technique = currentTechnique(player);
		if (technique.isEmpty()) {
			player.sendSystemMessage(Component.literal("Choose a technique first with /jjk gui."), true);
			return false;
		}
		if (isTechniqueDisabled(player)) {
			long remainingSeconds = Math.max(1L,
					(player.getAttachedOrCreate(TECHNIQUE_DISABLED_UNTIL_MS) - System.currentTimeMillis() + 999L) / 1000L);
			player.sendSystemMessage(Component.literal("Your cursed technique is suppressed for " + remainingSeconds + " more seconds."), true);
			return false;
		}
		if (slot < 0 || slot >= 3 || slot >= technique.orElseThrow().abilities().size()) return false;
		if (slot == 0 && technique.orElseThrow().id().equals(RyuIshigoriTechnique.TECHNIQUE.id())) {
			RyuIshigoriTechnique.pressGraniteBlast(player);
			return true;
		}
		if (slot == 1 && technique.orElseThrow().id().equals(ChosoTechnique.TECHNIQUE.id())) {
			return ChosoTechnique.activateSupernova(player);
		}
		if (slot == 1 && technique.orElseThrow().id().equals(MahitoTechnique.TECHNIQUE.id())) {
			return MahitoTechnique.selfTransfiguration(player);
		}
		if (slot == 1 && technique.orElseThrow().id().equals(MegumiFushiguroTechnique.TECHNIQUE.id())) {
			return MegumiFushiguroTechnique.summonSelected(player);
		}
		if (technique.orElseThrow().id().equals(SatoruGojoTechnique.TECHNIQUE.id())
				&& slot == 0 && SatoruGojoTechnique.isBlueActive(player)) {
			SatoruGojoTechnique.cancelBlue(player);
			return true;
		}
		Ability ability = technique.orElseThrow().abilities().get(slot);
		String abilityId = ability.id().toString();
		if (ability.repeatAction() != null && abilityId.equals(ACTIVE_MODES.get(player.getUUID()))) {
			ability.repeatAction().accept(player);
			ability.visualEffect().accept(player);
			ACTIVE_MODES.remove(player.getUUID());
			return true;
		}
		if (!ability.requirement().test(player)) {
			player.sendSystemMessage(ability.requirementMessage(), true);
			return false;
		}

		Map<String, Long> playerCooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>());
		long now = player.level().getServer().getTickCount();
		Long expiresAt = playerCooldowns.get(abilityId);
		if (expiresAt != null && expiresAt > now) {
			ServerPlayNetworking.send(player, new CooldownPayload(slot, (int) (expiresAt - now)));
			player.sendSystemMessage(Component.literal(ability.name().getString() + " is still recharging."), true);
			return false;
		}

		int currentEnergy = player.getAttachedOrCreate(CURSED_ENERGY);
		if (!TogeInumakiTechnique.checkAbilityUse(player, currentEnergy, ability.cursedEnergyCost())) return false;
		int abilityCost = ability.cursedEnergyCost() + TogeInumakiTechnique.abilitySurcharge(player);
		if (currentEnergy < abilityCost) {
			player.sendSystemMessage(Component.literal("Not enough CE: need " + abilityCost
					+ " including throat soreness, you have " + currentEnergy + "."), true);
			return false;
		}

		playerCooldowns.remove(abilityId);
		ability.action().accept(player);
		setCursedEnergy(player, currentEnergy - abilityCost, technique.orElseThrow().maxCursedEnergy());
		TogeInumakiTechnique.onAbilityUsed(player);
		if (ability.repeatAction() != null) ACTIVE_MODES.put(player.getUUID(), abilityId);
		ability.visualEffect().accept(player);
		if (ability.cooldownTicks() > 0) {
			playerCooldowns.put(abilityId, now + ability.cooldownTicks());
			ServerPlayNetworking.send(player, new CooldownPayload(slot, ability.cooldownTicks()));
		}
		return true;
	}

	private static void handleAbilityInput(ServerPlayer player, UseAbilityPayload payload) {
		if (payload.slot() == 0 && currentTechnique(player)
				.filter(technique -> technique.id().equals(RyuIshigoriTechnique.TECHNIQUE.id())).isPresent()) {
			if (payload.input() == ABILITY_INPUT_PRESS) RyuIshigoriTechnique.pressGraniteBlast(player);
			else if (payload.input() == ABILITY_INPUT_RELEASE) RyuIshigoriTechnique.releaseGraniteBlast(player);
			return;
		}
		if (payload.slot() == 0 && currentTechnique(player)
				.filter(technique -> technique.id().equals(ChosoTechnique.TECHNIQUE.id())).isPresent()) {
			if (payload.input() == ABILITY_INPUT_PRESS) ChosoTechnique.pressPiercingBlood(player);
			else if (payload.input() == ABILITY_INPUT_RELEASE) ChosoTechnique.releasePiercingBlood(player);
			return;
		}
		if (payload.input() == ABILITY_INPUT_CLICK) activateAbility(player, payload.slot());
	}

	static int cooldownRemaining(ServerPlayer player, Identifier abilityId) {
		Map<String, Long> playerCooldowns = COOLDOWNS.get(player.getUUID());
		if (playerCooldowns == null) return 0;
		return (int) Math.max(0L, playerCooldowns.getOrDefault(abilityId.toString(), 0L)
				- player.level().getServer().getTickCount());
	}

	static boolean isTechniqueDisabled(ServerPlayer player) {
		return player.getAttachedOrCreate(TECHNIQUE_DISABLED_UNTIL_MS) > System.currentTimeMillis();
	}

	static void clearActiveMode(ServerPlayer player, Identifier abilityId) {
		ACTIVE_MODES.remove(player.getUUID(), abilityId.toString());
	}

	static void setCustomCooldown(ServerPlayer player, Identifier abilityId, int slot, int durationTicks) {
		if (durationTicks <= 0) return;
		long now = player.level().getServer().getTickCount();
		COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>())
				.put(abilityId.toString(), now + durationTicks);
		ServerPlayNetworking.send(player, new CooldownPayload(slot, durationTicks));
	}

	static void reduceCooldown(ServerPlayer player, Identifier abilityId, int slot, int ticks) {
		if (ticks <= 0) return;
		Map<String, Long> playerCooldowns = COOLDOWNS.get(player.getUUID());
		if (playerCooldowns == null) return;
		String key = abilityId.toString();
		Long expiresAt = playerCooldowns.get(key);
		if (expiresAt == null) return;
		long now = player.level().getServer().getTickCount();
		long remaining = Math.max(0L, expiresAt - now - ticks);
		if (remaining == 0L) playerCooldowns.remove(key);
		else playerCooldowns.put(key, now + remaining);
		ServerPlayNetworking.send(player, new CooldownPayload(slot, (int) remaining));
	}

	static void armHanaAbility(ServerPlayer player, Identifier abilityId) {
		HANA_PENDING_ABILITIES.put(player.getUUID(), abilityId.toString());
		if (HanaKurusuTechnique.TECHNIQUE_EXTINGUISHMENT.equals(abilityId)) {
			player.sendSystemMessage(Component.literal("Technique Extinguishment ready: punch a player with an empty hand."), true);
		} else {
			player.sendSystemMessage(Component.literal("Jacob's Ladder ready: hit an entity to call down the beam."), true);
		}
	}

	private static void applyHanaHitAbility(LivingEntity target, DamageSource source, float baseDamage,
			float damageTaken, boolean blocked) {
		if (blocked || damageTaken <= 0 || !(source.getEntity() instanceof ServerPlayer attacker)
				|| !HanaKurusuTechnique.isHana(attacker) || isTechniqueDisabled(attacker)) return;

		String abilityId = HANA_PENDING_ABILITIES.get(attacker.getUUID());
		if (HanaKurusuTechnique.TECHNIQUE_EXTINGUISHMENT.toString().equals(abilityId)) {
			if (!(target instanceof ServerPlayer victim) || source.getDirectEntity() != attacker
					|| !attacker.getMainHandItem().isEmpty()) return;
			HANA_PENDING_ABILITIES.remove(attacker.getUUID());
			suppressTechnique(victim, 8_000L);
			attacker.sendSystemMessage(Component.literal("Technique Extinguishment suppressed "
					+ victim.getName().getString() + " for 8 seconds."), true);
			TechniqueVfx.techniqueExtinguishmentHit(victim.level(), victim.position());
		} else if (HanaKurusuTechnique.JACOBS_LADDER.toString().equals(abilityId) && target != attacker) {
			HANA_PENDING_ABILITIES.remove(attacker.getUUID());
			castJacobsLadder(attacker, target);
		}
	}

	private static void suppressTechnique(ServerPlayer target, long durationMs) {
		disableTechnique(target, durationMs, true);
	}

	static void disableTechnique(ServerPlayer target, long durationMs) {
		disableTechnique(target, durationMs, false);
	}

	private static void disableTechnique(ServerPlayer target, long durationMs, boolean drainEnergy) {
		long now = System.currentTimeMillis();
		long until = Math.max(target.getAttachedOrCreate(TECHNIQUE_DISABLED_UNTIL_MS), now + durationMs);
		target.setAttached(TECHNIQUE_DISABLED_UNTIL_MS, until);
		MakiZeninTechnique.clear(target);
		InoTakumaTechnique.clear(target);
		UtahimeIoriTechnique.clear(target);
		AoiTodoTechnique.clear(target);
		SatoruGojoTechnique.clear(target);
		TojiFushiguroTechnique.clear(target);
		HajimeKashimoTechnique.clear(target);
		HiromiHigurumaTechnique.clear(target);
		TogeInumakiTechnique.clear(target);
		MegumiFushiguroTechnique.clear(target);
		NaoyaZeninTechnique.clear(target);
		ChosoTechnique.clear(target);
		MahitoTechnique.clear(target);
		int maximum = currentTechnique(target).map(Technique::maxCursedEnergy).orElse(0);
		if (drainEnergy) setCursedEnergy(target, 0, maximum);

		UUID targetId = target.getUUID();
		SIMPLE_DOMAINS.remove(targetId);
		MASS_TREATMENTS.remove(targetId);
		ACTIVE_MODES.remove(targetId);
		JiroAwasakaTechnique.clear(target);
		IoriHazenokiTechnique.clear(target);
		RyuIshigoriTechnique.clear(target);
		MIRACLE_PENDING.remove(targetId);
		MIRACLE_INVULNERABILITY.remove(targetId);
		INTERCEPTIONS.remove(targetId);
		HANA_PENDING_ABILITIES.remove(targetId);
		if (THROWN_SWORDS.containsKey(targetId)) returnThrownSword(target);

		if (currentTechnique(target).filter(technique -> technique.id().equals(TechniqueRegistry.KASUMI_MIWA.id())).isPresent()) {
			target.removeEffect(MobEffects.HASTE);
			target.removeEffect(MobEffects.WEAKNESS);
		} else if (currentTechnique(target).filter(technique -> technique.id().equals(TechniqueRegistry.SHOKO_IEIRI.id())
				|| technique.id().equals(TechniqueRegistry.HARUTA_SHIGEMO.id())).isPresent()) {
			target.removeEffect(MobEffects.REGENERATION);
		}
		updateHarutaSwordAppearance(target, false);
		target.sendSystemMessage(Component.literal("Your cursed technique is suppressed for "
				+ Math.max(1L, (until - now + 999L) / 1000L) + " seconds."), true);
	}

	private static void castJacobsLadder(ServerPlayer caster, LivingEntity struck) {
		ServerLevel level = caster.level();
		Vec3 center = struck.position();
		TechniqueVfx.jacobsLadderBeam(level, center);
		AABB beamBounds = new AABB(center.x - 5.0, level.getMinY(), center.z - 5.0,
				center.x + 5.0, level.getMaxY(), center.z + 5.0);
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, beamBounds,
				candidate -> candidate != caster && candidate.isAlive()
						&& squareHorizontalDistance(candidate.position(), center) <= 25.0);
		int hitCount = 0;
		for (LivingEntity victim : targets) {
			if (victim instanceof ServerPlayer player) suppressTechnique(player, 20_000L);
			boolean damaged = victim.hurtServer(level,
					caster.damageSources().source(ModDamageTypes.JACOBS_LADDER, caster, caster), 8.0f);
			if (damaged) {
				TechniqueVfx.jacobsLadderHit(level, victim.position());
				if (victim.isAlive()) {
					long tick = level.getServer().getTickCount();
					JACOBS_LADDER_LIFTS.put(victim.getUUID(), new JacobsLadderLift(level, victim,
							victim.getY() + 1.5, tick + 40L));
				}
				hitCount++;
			}
		}
		caster.sendSystemMessage(Component.literal("Jacob's Ladder damaged " + hitCount + " entities."), true);
	}

	private static double squareHorizontalDistance(Vec3 first, Vec3 second) {
		double dx = first.x - second.x;
		double dz = first.z - second.z;
		return dx * dx + dz * dz;
	}

	private static void tickJacobsLadderLifts(long tick) {
		Iterator<Map.Entry<UUID, JacobsLadderLift>> iterator = JACOBS_LADDER_LIFTS.entrySet().iterator();
		while (iterator.hasNext()) {
			JacobsLadderLift lift = iterator.next().getValue();
			LivingEntity entity = lift.entity();
			if (!entity.isAlive() || entity.level() != lift.level() || tick >= lift.expiresAt()) {
				if (entity.isAlive() && entity.getDeltaMovement().y > 0.0) {
					Vec3 velocity = entity.getDeltaMovement();
					entity.setDeltaMovement(velocity.x, 0.0, velocity.z);
				}
				iterator.remove();
				continue;
			}
			if (entity.getY() >= lift.maximumY()) {
				entity.setPos(entity.getX(), lift.maximumY(), entity.getZ());
				Vec3 velocity = entity.getDeltaMovement();
				entity.setDeltaMovement(velocity.x, 0.0, velocity.z);
				iterator.remove();
				continue;
			}
			Vec3 velocity = entity.getDeltaMovement();
			entity.setDeltaMovement(velocity.x, 0.06, velocity.z);
		}
	}

	private static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
		if (victim instanceof ServerPlayer player) {
			if (HanaKurusuTechnique.isHana(player) && !isTechniqueDisabled(player)
					&& source.is(DamageTypes.FALL) && player.fallDistance > 4.0f) {
				TechniqueVfx.angelicWings(player);
				return false;
			}
			Long invulnerableUntil = MIRACLE_INVULNERABILITY.get(player.getUUID());
			if (invulnerableUntil != null) {
				if (player.level().getServer().getTickCount() < invulnerableUntil) return false;
				MIRACLE_INVULNERABILITY.remove(player.getUUID());
			}
			Long interceptionUntil = INTERCEPTIONS.get(player.getUUID());
			if (interceptionUntil != null && player.level().getServer().getTickCount() < interceptionUntil
					&& isHaruta(player) && HarutaShigemoTechnique.holdingSword(player)
					&& source.getDirectEntity() instanceof Projectile projectile && projectile.getOwner() != player) {
				deflectProjectile(player, projectile);
				return false;
			}
		}
		if (APPLYING_DOMAIN_COUNTER.get()) return true;
		if (consumeReverseTechniqueMode(victim, source)) return false;
		if (!(victim instanceof ServerPlayer owner) || amount <= 0) return true;
		SimpleDomain domain = SIMPLE_DOMAINS.get(owner.getUUID());
		if (domain == null) return true;
		if (!isValidDomain(owner, domain)) {
			SIMPLE_DOMAINS.remove(owner.getUUID());
			return true;
		}

		if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == owner
				|| (!(attacker instanceof Enemy) && !(attacker instanceof ServerPlayer))
				|| attacker.level() != domain.level()
				|| attacker.distanceToSqr(domain.center()) > KasumiMiwaTechnique.SIMPLE_DOMAIN_RADIUS * KasumiMiwaTechnique.SIMPLE_DOMAIN_RADIUS) return true;

		APPLYING_DOMAIN_COUNTER.set(true);
		try {
			attacker.hurtServer(domain.level(), owner.damageSources().playerAttack(owner), amount * 0.5f);
		} finally {
			APPLYING_DOMAIN_COUNTER.set(false);
		}
		return false;
	}

	private static boolean preventMiracleDeath(LivingEntity victim, DamageSource source, float damage) {
		if (!(victim instanceof ServerPlayer player)) return true;
		MIRACLE_PENDING.remove(player.getUUID());
		if (isTechniqueDisabled(player) || !isHaruta(player) || !(source.getEntity() instanceof ServerPlayer attacker)
				|| attacker == player || player.getAttachedOrCreate(MIRACLES) <= 0) return true;

		setMiracles(player, player.getAttachedOrCreate(MIRACLES) - 1);
		player.setHealth(8.0f);
		player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
				net.minecraft.world.effect.MobEffects.REGENERATION, 200, 0, true, false, false));
		MIRACLE_INVULNERABILITY.put(player.getUUID(), (long) player.level().getServer().getTickCount() + 40L);
		player.sendSystemMessage(Component.literal("Miracle used! You survived with 4 hearts and are invulnerable for 2 seconds."), true);
		TechniqueVfx.miracleRescue(player);
		return false;
	}

	private static void applySneakAttack(LivingEntity target, DamageSource source, float baseDamage,
			float damageTaken, boolean blocked) {
		if (APPLYING_SNEAK_BONUS.get() || blocked || damageTaken <= 0
				|| !(source.getEntity() instanceof ServerPlayer attacker) || source.getDirectEntity() != attacker
				|| attacker == target || isTechniqueDisabled(attacker) || !isHaruta(attacker)) return;
		Vec3 toAttacker = attacker.position().subtract(target.position()).multiply(1.0, 0.0, 1.0).normalize();
		double yaw = Math.toRadians(target.getYRot());
		Vec3 facing = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		if (facing.dot(toAttacker) >= -0.5) return;

		APPLYING_SNEAK_BONUS.set(true);
		try {
			target.hurtServer(attacker.level(), attacker.damageSources().playerAttack(attacker), 1.5f);
		} finally {
			APPLYING_SNEAK_BONUS.set(false);
		}
	}

	private static boolean consumeReverseTechniqueMode(LivingEntity victim, DamageSource source) {
		if (!(victim instanceof ServerPlayer target) || !(source.getEntity() instanceof ServerPlayer healer)
				|| healer == target || isTechniqueDisabled(healer) || !ShokoIeiriTechnique.REVERSE_TECHNIQUE.toString()
				.equals(ACTIVE_MODES.get(healer.getUUID())) || !healer.getMainHandItem().isEmpty()) return false;
		ACTIVE_MODES.remove(healer.getUUID());
		ShokoIeiriTechnique.applyToPunchedPlayer(healer, target);
		return true;
	}

	static boolean hasSimpleDomain(ServerPlayer player) {
		SimpleDomain domain = SIMPLE_DOMAINS.get(player.getUUID());
		return domain != null && isValidDomain(player, domain);
	}

	static void startSimpleDomain(ServerPlayer player) {
		long tick = player.level().getServer().getTickCount();
		SimpleDomain domain = new SimpleDomain(player.level(), player.position(), tick);
		SIMPLE_DOMAINS.put(player.getUUID(), domain);
		player.sendSystemMessage(Component.literal("Simple Domain active. Keep your sword out; movement input ends it."), true);
	}

	static void startMassTreatment(ServerPlayer player) {
		MASS_TREATMENTS.put(player.getUUID(), player.level().getServer().getTickCount() + 220L);
		ShokoIeiriTechnique.tickMassTreatment(player);
		player.sendSystemMessage(Component.literal("Mass Treatment active for 11 seconds."), true);
	}

	private static void deflectProjectiles(ServerLevel level) {
		long tick = level.getServer().getTickCount();
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			Long expiresAt = INTERCEPTIONS.get(player.getUUID());
			if (player.level() != level || expiresAt == null || tick >= expiresAt
					|| !player.isAlive() || !isHaruta(player) || !HarutaShigemoTechnique.holdingSword(player)) continue;
			var area = player.getBoundingBox().inflate(2.0);
			for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area,
					candidate -> candidate.isAlive() && candidate.getOwner() != player
							&& candidate.getDeltaMovement().lengthSqr() > 0.01)) {
				deflectProjectile(player, projectile);
			}
		}
	}

	private static void deflectProjectile(ServerPlayer player, Projectile projectile) {
		Vec3 velocity = projectile.getDeltaMovement();
		if (velocity.lengthSqr() <= 0.01) return;
		projectile.setOwner(player);
		projectile.setDeltaMovement(velocity.scale(-1.0));
		projectile.setPos(projectile.position().subtract(velocity.normalize().scale(0.25)));
		TechniqueVfx.projectileDeflected(player.level(), projectile.position());
	}

	private static void tickThrownSwords(MinecraftServer server, long tick) {
		Iterator<Map.Entry<UUID, ThrownSwordState>> iterator = THROWN_SWORDS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
			ThrownSwordState state = entry.getValue();
			if (owner == null) {
				state.projectile.discard();
				iterator.remove();
				continue;
			}
			if (tick >= state.returnAt || !state.projectile.isAlive()) {
				state.projectile.discard();
				giveSwordBack(owner, state);
				iterator.remove();
				continue;
			}
			if (state.stopped) continue;

			Vec3 position = state.projectile.position();
			LivingEntity target = state.level.getEntitiesOfClass(LivingEntity.class,
					state.projectile.getBoundingBox().inflate(0.9), candidate -> candidate.isAlive()
							&& !candidate.getUUID().equals(entry.getKey())
							&& candidate.distanceToSqr(position) <= 2.25).stream().findFirst().orElse(null);
			if (target != null) {
				target.hurtServer(state.level, owner.damageSources().playerAttack(owner), (float) state.damage);
				stopThrownSword(state);
				continue;
			}

			if (position.distanceToSqr(state.origin) >= 100.0) {
				stopThrownSword(state);
				continue;
			}
			if (position.distanceToSqr(state.lastPosition) < 0.0001) state.stalledTicks++;
			else state.stalledTicks = 0;
			state.lastPosition = position;
			if (state.stalledTicks >= 3) stopThrownSword(state);
		}
	}

	private static void stopThrownSword(ThrownSwordState state) {
		state.stopped = true;
		state.projectile.setDeltaMovement(Vec3.ZERO);
	}

	private static void returnThrownSword(ServerPlayer owner) {
		ThrownSwordState state = THROWN_SWORDS.remove(owner.getUUID());
		if (state == null) return;
		state.projectile.discard();
		giveSwordBack(owner, state);
	}

	private static void giveSwordBack(ServerPlayer owner, ThrownSwordState state) {
		ItemStack sword = state.sword.copy();
		if (!owner.addItem(sword) && !sword.isEmpty()) {
			state.level.addFreshEntity(new ItemEntity(state.level, owner.getX(), owner.getY(), owner.getZ(), sword));
		}
		owner.sendSystemMessage(Component.literal("Your sword returned."), true);
	}

	private static void maintainDomain(ServerPlayer player, long tick) {
		SimpleDomain domain = SIMPLE_DOMAINS.get(player.getUUID());
		if (domain == null) return;
		if (!isValidDomain(player, domain)) {
			SIMPLE_DOMAINS.remove(player.getUUID());
			player.sendSystemMessage(Component.literal("Simple Domain ended."), true);
			return;
		}
		if (isMovingByInput(player)) {
			SIMPLE_DOMAINS.remove(player.getUUID());
			player.sendSystemMessage(Component.literal("Simple Domain ended because you moved."), true);
			return;
		}

		// Follow involuntary knockback and player collisions without treating them as movement input.
		domain.setCenter(player.position());
		if (tick - domain.lastEnergyDrainTick() >= 20L) {
			int energy = player.getAttachedOrCreate(CURSED_ENERGY);
			if (energy < 2) {
				SIMPLE_DOMAINS.remove(player.getUUID());
				player.sendSystemMessage(Component.literal("Simple Domain ended: not enough cursed energy."), true);
				return;
			}
			setCursedEnergy(player, energy - 2, TechniqueRegistry.KASUMI_MIWA.maxCursedEnergy());
			domain.setLastEnergyDrainTick(tick);
		}
		if (tick % 5 == 0) TechniqueVfx.simpleDomainRing(domain.level(), domain.center());
	}

	private static boolean isValidDomain(ServerPlayer player, SimpleDomain domain) {
		return player.isAlive() && player.level() == domain.level()
				&& KasumiMiwaTechnique.holdingSword(player);
	}

	private static boolean isMovingByInput(ServerPlayer player) {
		var input = player.getLastClientInput();
		return input != null && (input.forward() || input.backward() || input.left() || input.right() || input.jump());
	}

	static void setCursedEnergy(ServerPlayer player, int energy, int maximum) {
		int clamped = Math.max(0, Math.min(energy, maximum));
		if (player.getAttachedOrCreate(CURSED_ENERGY) == clamped) return;
		player.setAttached(CURSED_ENERGY, clamped);
		ServerPlayNetworking.send(player, new CursedEnergyPayload(clamped, maximum));
	}

	private static void syncPlayerState(ServerPlayer player) {
		syncTechnique(player);
		syncCooldowns(player);
		syncCursedEnergy(player);
		syncMiracles(player);
	}

	private static void syncTechnique(ServerPlayer player) {
		ServerPlayNetworking.send(player, new TechniqueStatePayload(player.getAttachedOrCreate(TECHNIQUE)));
	}

	private static void syncCooldowns(ServerPlayer player) {
		var technique = currentTechnique(player);
		if (technique.isEmpty()) return;
		Map<String, Long> playerCooldowns = COOLDOWNS.get(player.getUUID());
		if (playerCooldowns == null) return;
		long now = player.level().getServer().getTickCount();
		for (int slot = 0; slot < technique.orElseThrow().abilities().size() && slot < 3; slot++) {
			Ability ability = technique.orElseThrow().abilities().get(slot);
			Long expiresAt = playerCooldowns.get(ability.id().toString());
			if (expiresAt != null && expiresAt > now) {
				ServerPlayNetworking.send(player, new CooldownPayload(slot, (int) (expiresAt - now)));
			}
		}
	}

	private static void syncCursedEnergy(ServerPlayer player) {
		var technique = currentTechnique(player);
		if (technique.isEmpty()) {
			ServerPlayNetworking.send(player, new CursedEnergyPayload(0, 0));
			return;
		}
		int maximum = technique.orElseThrow().maxCursedEnergy();
		int energy = isTechniqueDisabled(player) ? 0
				: Math.max(0, Math.min(player.getAttachedOrCreate(CURSED_ENERGY), maximum));
		player.setAttached(CURSED_ENERGY, energy);
		ServerPlayNetworking.send(player, new CursedEnergyPayload(energy, maximum));
	}

	private static void syncMiracles(ServerPlayer player) {
		int count = isHaruta(player) ? player.getAttachedOrCreate(MIRACLES) : 0;
		ServerPlayNetworking.send(player, new MiracleStatePayload(Math.max(0, Math.min(count, 6))));
	}

	private static java.util.Optional<Technique> currentTechnique(ServerPlayer player) {
		return TechniqueRegistry.find(Identifier.tryParse(player.getAttachedOrCreate(TECHNIQUE)));
	}

	static void openPicker(ServerPlayer player) {
		TechniquePickerMenu.open(player);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
		return new CustomPacketPayload.Type<>(id(path));
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static final class SimpleDomain {
		private final ServerLevel level;
		private Vec3 center;
		private long lastEnergyDrainTick;

		private SimpleDomain(ServerLevel level, Vec3 center, long createdAtTick) {
			this.level = level;
			this.center = center;
			this.lastEnergyDrainTick = createdAtTick;
		}

		private ServerLevel level() { return level; }
		private Vec3 center() { return center; }
		private void setCenter(Vec3 center) { this.center = center; }
		private long lastEnergyDrainTick() { return lastEnergyDrainTick; }
		private void setLastEnergyDrainTick(long tick) { lastEnergyDrainTick = tick; }
	}

	private static final class ThrownSwordState {
		private final ServerLevel level;
		private final ItemEntity projectile;
		private final ItemStack sword;
		private final Vec3 origin;
		private final Vec3 direction;
		private final double damage;
		private final long returnAt;
		private Vec3 lastPosition;
		private int stalledTicks;
		private boolean stopped;

		private ThrownSwordState(ServerLevel level, ItemEntity projectile, ItemStack sword, Vec3 origin,
				Vec3 direction, double damage, long returnAt) {
			this.level = level;
			this.projectile = projectile;
			this.sword = sword;
			this.origin = origin;
			this.direction = direction;
			this.damage = damage;
			this.returnAt = returnAt;
			this.lastPosition = origin;
		}
	}

	private record JacobsLadderLift(ServerLevel level, LivingEntity entity, double maximumY, long expiresAt) { }

	public record UseAbilityPayload(int slot, int input) implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return USE_ABILITY_TYPE; }
	}
	public record TechniqueStatePayload(String techniqueId) implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return TECHNIQUE_STATE_TYPE; }
	}
	public record CooldownPayload(int slot, int remainingTicks) implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return COOLDOWN_TYPE; }
	}
	public record CursedEnergyPayload(int current, int maximum) implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return CURSED_ENERGY_TYPE; }
	}
	public record MiracleStatePayload(int count) implements CustomPacketPayload {
		@Override public Type<? extends CustomPacketPayload> type() { return MIRACLE_STATE_TYPE; }
	}
}
