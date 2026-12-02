package com.jjkmod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Server-sent effects registered by each ability. New abilities provide their own activation effect here. */
public final class TechniqueVfx {
	private static final int DOMAIN_RING_POINTS = 28;
	private static final int SWEEP_POINTS = 28;

	private TechniqueVfx() { }

	public static void simpleDomainActivation(ServerPlayer player) {
		simpleDomainRing(player.level(), player.position());
	}

	public static void rantaGaze(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		for (int i = 1; i <= 8; i++) {
			Vec3 point = eye.add(direction.scale(i * 0.45));
			player.level().sendParticles(ParticleTypes.GLOW, point.x, point.y, point.z, 2,
					0.04, 0.04, 0.04, 0.01);
		}
	}

	public static void inverseThreshold(ServerPlayer player) {
		Vec3 center = player.position();
		for (int i = 0; i < 16; i++) {
			double angle = Math.PI * 2.0 * i / 16.0;
			double x = center.x + Math.cos(angle) * 0.9;
			double z = center.z + Math.sin(angle) * 0.9;
			player.level().sendParticles(ParticleTypes.CRIT, x, center.y + 1.0, z, 1,
					0.02, 0.15, 0.02, 0.01);
		}
	}

	public static void bodilyDetonation(ServerPlayer player) {
		Vec3 hand = player.getEyePosition().add(player.getLookAngle().normalize().scale(0.45));
		player.level().sendParticles(ParticleTypes.SNOWFLAKE, hand.x, hand.y - 0.25, hand.z,
				12, 0.12, 0.12, 0.12, 0.02);
		explosiveDetonation(player.level(), player.position());
	}

	public static void explosiveCharge(ServerPlayer player) {
		Vec3 center = player.position();
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y + 1.0, center.z,
				5, 0.35, 0.55, 0.35, 0.02);
	}

	public static void explosiveDetonation(ServerLevel level, Vec3 center) {
		level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.5, center.z, 1,
				0, 0, 0, 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y + 0.5, center.z,
				40, 1.7, 1.0, 1.7, 0.12);
		level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.3, center.z,
				32, 1.5, 0.8, 1.5, 0.07);
		level.sendParticles(ParticleTypes.CLOUD, center.x, center.y + 0.4, center.z,
				36, 1.4, 0.65, 1.4, 0.1);
	}

	public static void hazenokiSnowballCreated(ServerPlayer player) {
		Vec3 hand = player.getEyePosition().add(player.getLookAngle().normalize().scale(0.45));
		player.level().sendParticles(ParticleTypes.FLAME, hand.x, hand.y, hand.z,
				8, 0.12, 0.12, 0.12, 0.02);
		player.level().sendParticles(ParticleTypes.CRIT, hand.x, hand.y, hand.z,
				8, 0.15, 0.15, 0.15, 0.03);
	}

	public static void graniteCharge(ServerPlayer player) {
		Vec3 center = player.getEyePosition();
		player.level().sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
				6, 0.16, 0.16, 0.16, 0.03);
	}

	public static void naoyaProjection(ServerPlayer player) {
		Vec3 center = player.position();
		player.level().sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y + 1.0, center.z,
				4, 0.35, 0.45, 0.35, 0.01);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y + 1.0, center.z,
				10, 0.5, 0.6, 0.5, 0.1);
	}

	public static void naoyaFrameFreeze(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		player.level().sendParticles(ParticleTypes.END_ROD, eye.x, eye.y, eye.z,
				10, 0.25, 0.25, 0.25, 0.03);
	}

	public static void naoyaFrameFrozen(LivingEntity target) {
		Vec3 center = target.getBoundingBox().getCenter();
		((ServerLevel) target.level()).sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
				16, 0.45, 0.7, 0.45, 0.01);
	}

	public static void chosoCharge(ServerPlayer player) {
		Vec3 center = player.getEyePosition().add(player.getLookAngle().normalize().scale(0.7));
		player.level().sendParticles(ParticleTypes.DRIPPING_DRIPSTONE_WATER, center.x, center.y, center.z,
				8, 0.12, 0.12, 0.12, 0.02);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
				6, 0.1, 0.1, 0.1, 0.03);
	}

	public static void mahitoTransfiguration(ServerPlayer player) {
		Vec3 center = player.position();
		player.level().sendParticles(ParticleTypes.SOUL, center.x, center.y + 1.0, center.z,
				18, 0.35, 0.65, 0.35, 0.08);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y + 1.0, center.z,
				10, 0.3, 0.5, 0.3, 0.06);
	}

	public static void piercingBlood(ServerLevel level, Vec3 start, Vec3 end) {
		Vec3 line = end.subtract(start);
		int steps = Math.max(1, (int) (line.length() / 0.35));
		for (int index = 0; index <= steps; index++) {
			Vec3 point = start.add(line.scale((double) index / steps));
			level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, point.x, point.y, point.z,
					2, 0.03, 0.03, 0.03, 0.01);
			if (index % 2 == 0) level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
					1, 0.02, 0.02, 0.02, 0.01);
		}
	}

	public static void graniteBlast(ServerLevel level, Vec3 start, Vec3 end) {
		Vec3 beam = end.subtract(start);
		int steps = Math.max(1, (int) (beam.length() / 0.45));
		for (int i = 0; i <= steps; i++) {
			Vec3 point = start.add(beam.scale((double) i / steps));
			level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 2,
					0.035, 0.035, 0.035, 0.015);
			if (i % 2 == 0) level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
					1, 0.025, 0.025, 0.025, 0.01);
		}
	}

	public static void cursedToolStrike(ServerLevel level, Vec3 position, int tint) {
		level.sendParticles(ParticleTypes.CRIT, position.x, position.y + 0.8, position.z,
				12, 0.25, 0.35, 0.25, 0.08);
		level.sendParticles(ParticleTypes.ENCHANTED_HIT, position.x, position.y + 0.9, position.z,
				8, 0.2, 0.3, 0.2, 0.04);
	}

	public static void chainExtension(ServerLevel level, Vec3 start, Vec3 end) {
		Vec3 line = end.subtract(start);
		int steps = Math.max(1, (int) (line.length() / 0.35));
		for (int i = 0; i <= steps; i++) {
			Vec3 point = start.add(line.scale((double) i / steps));
			if (i % 2 == 0) level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
					1, 0.025, 0.025, 0.025, 0.01);
		}
		level.sendParticles(ParticleTypes.ENCHANTED_HIT, end.x, end.y, end.z,
				8, 0.15, 0.15, 0.15, 0.03);
	}

	public static void simpleDomainRing(ServerLevel level, Vec3 center) {
		for (int i = 0; i < DOMAIN_RING_POINTS; i++) {
			double angle = Math.PI * 2.0 * i / DOMAIN_RING_POINTS;
			double x = center.x + Math.cos(angle) * KasumiMiwaTechnique.SIMPLE_DOMAIN_RADIUS;
			double z = center.z + Math.sin(angle) * KasumiMiwaTechnique.SIMPLE_DOMAIN_RADIUS;
			level.sendParticles(ParticleTypes.SOUL, x, center.y + 0.06, z, 1, 0, 0, 0, 0);
		}
	}

	public static void reverseTechnique(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		for (int i = 0; i < 20; i++) {
			double angle = Math.PI * 2.0 * i / 20.0;
			double x = center.x + Math.cos(angle) * 0.75;
			double z = center.z + Math.sin(angle) * 0.75;
			double y = center.y + 0.45 + (i % 5) * 0.2;
			level.sendParticles(ParticleTypes.ENCHANTED_HIT, x, y, z, 1, 0, 0, 0, 0);
		}
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x, center.y + 1.0, center.z,
				8, 0.35, 0.45, 0.35, 0.02);
	}

	public static void reverseTechniqueHeal(ServerPlayer target) {
		ServerLevel level = target.level();
		level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1.0, target.getZ(),
				5, 0.35, 0.45, 0.35, 0.02);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 0.8, target.getZ(),
				10, 0.4, 0.5, 0.4, 0.03);
	}

	public static void massTreatment(ServerPlayer caster) {
		var area = caster.getBoundingBox().inflate(6.0);
		for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, area,
				candidate -> candidate.distanceToSqr(caster) <= 36.0)) {
			caster.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.0,
					target.getZ(), 5, 0.25, 0.35, 0.25, 0.02);
		}
	}

	public static void trickShot(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 start = player.getEyePosition().add(player.getLookAngle().scale(0.7));
		Vec3 direction = player.getLookAngle().normalize();
		for (int i = 0; i < 7; i++) {
			Vec3 point = start.add(direction.scale(i * 0.55));
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, point.x, point.y, point.z, 1, 0, 0, 0, 0);
			if ((i & 1) == 0) level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 2, 0.05, 0.05, 0.05, 0.02);
		}
	}

	public static void interception(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		for (int i = 0; i < 20; i++) {
			double angle = Math.PI * 2.0 * i / 20.0;
			double x = center.x + Math.cos(angle) * 0.9;
			double z = center.z + Math.sin(angle) * 0.9;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, center.y + 1.0, z, 1, 0, 0, 0, 0);
		}
	}

	public static void makiDodge(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 0.9, 0.0);
		player.level().sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z,
				4, 0.35, 0.45, 0.35, 0.01);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
				8, 0.35, 0.45, 0.35, 0.06);
	}

	public static void makiAirStep(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 0.15, 0.0);
		player.level().sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z,
				12, 0.3, 0.05, 0.3, 0.03);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
				6, 0.25, 0.15, 0.25, 0.04);
	}

	public static void kaichiLaunch(ServerPlayer player) {
		Vec3 start = player.getEyePosition().add(player.getLookAngle().normalize().scale(0.8));
		player.level().sendParticles(ParticleTypes.ENCHANTED_HIT, start.x, start.y, start.z,
				14, 0.18, 0.18, 0.18, 0.08);
	}

	public static void kaichiMissile(ServerLevel level, Vec3 position, Vec3 direction, int age, boolean empowered) {
		Vec3 side = direction.cross(new Vec3(0.0, 1.0, 0.0));
		if (side.lengthSqr() < 0.001) side = direction.cross(new Vec3(1.0, 0.0, 0.0));
		side = side.normalize();
		Vec3 up = direction.cross(side).normalize();
		double radius = empowered ? 0.28 : 0.16;
		double angle = age * 0.7;
		Vec3 spiral = side.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
		Vec3 point = position.add(spiral);
		level.sendParticles(empowered ? ParticleTypes.FLAME : ParticleTypes.ENCHANTED_HIT,
				point.x, point.y, point.z, empowered ? 4 : 2, 0.025, 0.025, 0.025, 0.015);
		level.sendParticles(ParticleTypes.BUBBLE, position.x, position.y, position.z,
				2, 0.07, 0.07, 0.07, 0.01);
	}

	public static void reiki(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 0.9, 0.0);
		player.level().sendParticles(ParticleTypes.BUBBLE, center.x, center.y, center.z,
				24, 0.45, 0.65, 0.45, 0.04);
		player.level().sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z,
				12, 0.35, 0.55, 0.35, 0.02);
	}

	public static void hairScorpionActivation(ServerPlayer player) {
		Vec3 start = player.getEyePosition();
		Vec3 end = start.add(player.getLookAngle().normalize().scale(5.0));
		ServerLevel level = player.level();
		Vec3 line = end.subtract(start);
		int steps = Math.max(1, (int) (line.length() / 0.25));
		for (int i = 0; i <= steps; i++) {
			Vec3 point = start.add(line.scale((double) i / steps));
			level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
					2, 0.025, 0.025, 0.025, 0.01);
			if (i % 3 == 0) level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
					point.x, point.y, point.z, 1, 0.015, 0.015, 0.015, 0.0);
		}
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, end.x, end.y, end.z, 1, 0, 0, 0, 0);
	}

	public static void hairSweepActivation(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		for (int i = 0; i < 32; i++) {
			double angle = Math.PI * 2.0 * i / 32.0;
			double x = center.x + Math.cos(angle) * 2.5;
			double z = center.z + Math.sin(angle) * 2.5;
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, x, center.y + 0.9, z, 1, 0, 0, 0, 0);
		}
		level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, center.x, center.y + 1.0, center.z,
				18, 1.2, 0.5, 1.2, 0.01);
	}

	public static void ritualCharge(ServerPlayer player, boolean amplified) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		level.sendParticles(amplified ? ParticleTypes.ENCHANT : ParticleTypes.NOTE,
				center.x, center.y + 1.0, center.z, 12, 0.35, 0.65, 0.35, 0.03);
		double radius = amplified ? 1.8 : 1.2;
		for (int i = 0; i < 16; i++) {
			double angle = Math.PI * 2.0 * i / 16.0;
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			level.sendParticles(ParticleTypes.END_ROD, x, center.y + 0.08, z, 1, 0, 0, 0, 0);
		}
	}

	public static void forbiddenRitualArea(ServerLevel level, Vec3 center, double radius, boolean amplified) {
		int points = 64;
		for (int i = 0; i < points; i++) {
			double angle = Math.PI * 2.0 * i / points;
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			level.sendParticles(amplified ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT,
					x, center.y + 0.08, z, 1, 0, 0, 0, 0);
		}
		level.sendParticles(amplified ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.NOTE,
				center.x, center.y + 0.3, center.z, amplified ? 12 : 8,
				radius * 0.25, 0.15, radius * 0.25, 0.02);
	}

	public static void boogieWoogie(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(),
				16, 0.35, 0.55, 0.35, 0.08);
		player.level().sendParticles(ParticleTypes.NOTE, player.getX(), player.getY() + 1.0, player.getZ(),
				8, 0.3, 0.5, 0.3, 0.02);
	}

	public static void remoteSwap(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.NOTE, player.getX(), player.getY() + 1.0, player.getZ(),
				10, 0.3, 0.45, 0.3, 0.02);
	}

	public static void brotherlyBond(ServerPlayer player, double radius) {
		for (int i = 0; i < 24; i++) {
			double angle = Math.PI * 2.0 * i / 24.0;
			double x = player.getX() + Math.cos(angle) * radius;
			double z = player.getZ() + Math.sin(angle) * radius;
			player.level().sendParticles(ParticleTypes.NOTE, x, player.getY() + 0.08, z,
					1, 0, 0, 0, 0);
		}
	}

	public static void swapImpact(net.minecraft.server.level.ServerLevel level, Vec3 position) {
		level.sendParticles(ParticleTypes.CRIT, position.x, position.y + 0.9, position.z,
				16, 0.25, 0.45, 0.25, 0.06);
		level.sendParticles(ParticleTypes.NOTE, position.x, position.y + 1.0, position.z,
				10, 0.2, 0.35, 0.2, 0.03);
	}

	public static void infinityBlock(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
				8, 0.4, 0.5, 0.4, 0.015);
	}

	public static void blueActivation(ServerPlayer player) {
		blueOrb((ServerLevel) player.level(),
				player.getEyePosition().add(player.getLookAngle().scale(3.0)), player.level().getGameTime());
	}

	public static void blueOrb(ServerLevel level, Vec3 center, long tick) {
		for (int i = 0; i < 16; i++) {
			double angle = Math.PI * 2.0 * i / 16.0 + tick * 0.12;
			double y = Math.sin(angle * 2.0) * 0.55;
			double radius = 0.65 + Math.cos(angle * 3.0) * 0.12;
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			level.sendParticles(ParticleTypes.ENCHANT, x, center.y + y, z, 2,
					0.04, 0.04, 0.04, 0.01);
			level.sendParticles(ParticleTypes.END_ROD, x, center.y + y, z, 1, 0.01, 0.01, 0.01, 0.0);
		}
	}

	public static void redActivation(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.2, player.getZ(),
				12, 0.3, 0.45, 0.3, 0.04);
	}

	public static void redOrb(ServerLevel level, Vec3 center) {
		level.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 6,
				0.12, 0.12, 0.12, 0.02);
		level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, center.x, center.y, center.z,
				2, 0.04, 0.04, 0.04, 0.01);
	}

	public static void tojiFlashStep(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 0.9, 0.0);
		player.level().sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z,
				18, 0.3, 0.5, 0.3, 0.06);
		player.level().sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z,
				8, 0.2, 0.35, 0.2, 0.01);
	}

	public static void tojiLimitBreaker(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 1.0, 0.0);
		player.level().sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
				24, 0.5, 0.75, 0.5, 0.08);
		player.level().sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z,
				14, 0.35, 0.55, 0.35, 0.03);
	}

	public static void tojiCurseWrap(ServerPlayer player, long tick) {
		double angle = tick * 0.18;
		for (int point = 0; point < 4; point++) {
			double orbit = angle + Math.PI * 2.0 * point / 4.0;
			double x = player.getX() + Math.cos(orbit) * 0.48;
			double z = player.getZ() + Math.sin(orbit) * 0.48;
			double y = player.getY() + 0.35 + ((point + (int) (tick / 10L)) % 4) * 0.48;
			player.level().sendParticles(ParticleTypes.SMOKE, x, y, z, 1, 0.015, 0.02, 0.015, 0.005);
		}
	}

	public static void tojiAfterimage(ServerLevel level, Vec3 start, Vec3 end, long tick) {
		Vec3 line = end.subtract(start);
		for (int point = 0; point <= 8; point += 2) {
			Vec3 position = start.add(line.scale(point / 8.0)).add(0.0, 0.9, 0.0);
			level.sendParticles(ParticleTypes.CLOUD, position.x, position.y, position.z,
					2, 0.08, 0.25, 0.08, 0.01);
			if ((tick & 1L) == 0L) {
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, position.x, position.y, position.z,
						1, 0, 0, 0, 0);
			}
		}
	}

	public static void kashimoElectricity(ServerPlayer player) {
		Vec3 center = player.position().add(0.0, 1.0, 0.0);
		player.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z,
				24, 0.45, 0.65, 0.45, 0.08);
		player.level().sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
				10, 0.25, 0.4, 0.25, 0.04);
	}

	public static void kashimoShock(ServerLevel level, Vec3 position) {
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, position.x, position.y + 0.8, position.z,
				18, 0.35, 0.55, 0.35, 0.12);
		level.sendParticles(ParticleTypes.FLAME, position.x, position.y + 0.7, position.z,
				8, 0.2, 0.3, 0.2, 0.03);
	}

	public static void higurumaConfiscation(ServerLevel level, Vec3 position) {
		level.sendParticles(ParticleTypes.END_ROD, position.x, position.y + 1.0, position.z,
				14, 0.3, 0.55, 0.3, 0.035);
		level.sendParticles(ParticleTypes.CRIT, position.x, position.y + 0.8, position.z,
				10, 0.25, 0.4, 0.25, 0.06);
	}

	public static void inumakiCommand(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		for (int step = 1; step <= 8; step++) {
			Vec3 point = eye.add(direction.scale(step * 0.45));
			player.level().sendParticles(ParticleTypes.SONIC_BOOM, point.x, point.y, point.z,
					1, 0.02, 0.02, 0.02, 0.01);
		}
	}

	public static void inumakiImpact(ServerLevel level, Vec3 position) {
		level.sendParticles(ParticleTypes.EXPLOSION, position.x, position.y + 0.1, position.z,
				1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.CLOUD, position.x, position.y + 0.1, position.z,
				16, 0.6, 0.2, 0.6, 0.04);
		level.sendParticles(ParticleTypes.CRIT, position.x, position.y + 0.2, position.z,
				10, 0.45, 0.15, 0.45, 0.08);
	}

	public static void projectileDeflected(ServerLevel level, Vec3 position) {
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, position.x, position.y, position.z,
				8, 0.12, 0.12, 0.12, 0.04);
	}

	public static void miracleGained(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0,
				player.getZ(), 20, 0.35, 0.55, 0.35, 0.08);
	}

	public static void miracleRescue(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.0,
				player.getZ(), 32, 0.45, 0.7, 0.45, 0.1);
		player.level().sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.0,
				player.getZ(), 8, 0.35, 0.5, 0.35, 0.03);
	}

	public static void angelicWings(ServerPlayer player) {
		player.level().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.2, player.getZ(),
				18, 0.45, 0.12, 0.45, 0.02);
	}

	public static void techniqueExtinguishment(ServerPlayer player) {
		ServerLevel level = player.level();
		for (int i = 0; i < 12; i++) {
			double angle = Math.PI * 2.0 * i / 12.0;
			double x = player.getX() + Math.cos(angle) * 0.65;
			double z = player.getZ() + Math.sin(angle) * 0.65;
			level.sendParticles(ParticleTypes.END_ROD, x, player.getY() + 1.0, z, 1, 0, 0, 0, 0);
		}
	}

	public static void techniqueExtinguishmentHit(ServerLevel level, Vec3 target) {
		for (int i = 0; i < 20; i++) {
			double angle = Math.PI * 2.0 * i / 20.0;
			double x = target.x + Math.cos(angle) * 0.75;
			double z = target.z + Math.sin(angle) * 0.75;
			level.sendParticles(ParticleTypes.ENCHANTED_HIT, x, target.y + 0.9, z, 1, 0, 0, 0, 0);
		}
		level.sendParticles(ParticleTypes.END_ROD, target.x, target.y + 1.0, target.z,
				16, 0.25, 0.5, 0.25, 0.04);
	}

	public static void jacobsLadderActivation(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0, center.z,
				12, 0.25, 0.55, 0.25, 0.04);
		level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
	}

	public static void jacobsLadderBeam(ServerLevel level, Vec3 center) {
		for (double y = level.getMinY(); y < level.getMaxY(); y += 3.0) {
			level.sendParticles(ParticleTypes.END_ROD, center.x, y, center.z,
					3, 0.06, 1.6, 0.06, 0.01);
		}
		level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
		for (int i = 0; i < 32; i++) {
			double angle = Math.PI * 2.0 * i / 32.0;
			double x = center.x + Math.cos(angle) * 5.0;
			double z = center.z + Math.sin(angle) * 5.0;
			level.sendParticles(ParticleTypes.END_ROD, x, center.y + 0.05, z, 1, 0, 0, 0, 0);
		}
	}

	public static void jacobsLadderHit(ServerLevel level, Vec3 target) {
		level.sendParticles(ParticleTypes.END_ROD, target.x, target.y + 1.0, target.z,
				18, 0.25, 0.55, 0.25, 0.04);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.x, target.y + 0.8, target.z,
				12, 0.45, 0.65, 0.45, 0.06);
	}

	public static void swordSweep(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 center = player.position();
		for (int i = 0; i < SWEEP_POINTS; i++) {
			double angle = Math.PI * 2.0 * i / SWEEP_POINTS;
			double radius = 2.7;
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			double y = center.y + 0.85 + Math.sin(angle * 3.0) * 0.16;
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, x, y, z, 1, 0, 0, 0, 0);
			if ((i & 1) == 0) {
				level.sendParticles(ParticleTypes.CRIT, x, y + 0.12, z, 1, 0.04, 0.04, 0.04, 0.02);
			}
		}
	}
}
