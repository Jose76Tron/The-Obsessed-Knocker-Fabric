package io.github.jose76tron.obsessedknocker.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.EnumSet;
import java.util.Comparator;
import java.util.List;

/**
 * Conditional goals for the Knocker. The night stalking routine is driven by
 * KnockerEntity.tickStalk(); the goals only cover floating, fighting (RUSH / GUARDIAN),
 * doors and the guardian protection.
 */
public final class KnockerGoals {
	private KnockerGoals() {
	}

	public static class KnockerMeleeGoal extends MeleeAttackGoal {
		private final KnockerEntity knocker;

		public KnockerMeleeGoal(KnockerEntity mob) {
			super(mob, 1.8, true);
			this.knocker = mob;
		}

		@Override
		public boolean canUse() {
			return knocker.canFight() && super.canUse();
		}

		@Override
		public boolean canContinueToUse() {
			return knocker.canFight() && super.canContinueToUse();
		}
	}

	public static class KnockerOpenDoorGoal extends OpenDoorGoal {
		private final KnockerEntity knocker;

		public KnockerOpenDoorGoal(KnockerEntity mob) {
			super(mob, false);
			this.knocker = mob;
		}

		@Override
		public boolean canUse() {
			return knocker.canOpenDoorsNow() && super.canUse();
		}

		@Override
		public boolean canContinueToUse() {
			return knocker.canOpenDoorsNow() && super.canContinueToUse();
		}
	}

	/**
	 * Targets hostile monsters during the "Help" guardian mode.
	 */
	public static class KnockerProtectTargetGoal extends Goal {
		private final KnockerEntity knocker;
		private LivingEntity target;

		public KnockerProtectTargetGoal(KnockerEntity knocker) {
			this.knocker = knocker;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (!knocker.isProtectingPlayer() || knocker.isFrozen() || knocker.getMode() == KnockerMode.SLEEP) {
				return false;
			}
			double range = knocker.getMode() == KnockerMode.GUARDIAN ? 16.0 : 10.0;
			List<Monster> monsters = knocker.level().getEntities(
					EntityTypeTest.forClass(Monster.class),
					knocker.getBoundingBox().inflate(range),
					m -> m != knocker && m.isAlive() && !(m instanceof KnockerEntity));
			if (monsters.isEmpty()) {
				return false;
			}
			monsters.sort(Comparator.comparingDouble(m -> m.distanceToSqr(knocker)));
			this.target = monsters.get(0);
			return true;
		}

		@Override
		public void start() {
			knocker.setTarget(target);
		}

		@Override
		public boolean canContinueToUse() {
			if (target == null || !target.isAlive()) {
				return false;
			}
			if (!knocker.isProtectingPlayer() || knocker.isFrozen() || knocker.getMode() == KnockerMode.SLEEP) {
				return false;
			}
			return knocker.distanceToSqr(target) <= 30.0 * 30.0;
		}

		@Override
		public void stop() {
			if (knocker.getTarget() == target) {
				knocker.setTarget(null);
			}
			target = null;
		}
	}
}
