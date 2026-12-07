package de.agiehl;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrialTest {
    private final Player player = new Player("Ada");
    private final List<List<DieColor.Die>> waves = new ArrayList<>();
    private final Activity.Recorder log = (message, dice) -> {
        if (!dice.isEmpty()) {
            waves.add(dice);
        }
    };

    @Test
    void healthStaysWithinBounds() {
        assertThrows(GameRule.class, () -> player.adjustHealth(1));
        for (int i = 0; i < 6; i++) {
            player.adjustHealth(-1);
        }
        assertThrows(GameRule.class, () -> player.adjustHealth(-1));
        assertEquals(0, player.view().health());
        player.adjustHealth(1);
        assertEquals(1, player.view().health());
    }

    @Test
    void allFacesMatchIncludingCriticalFlag() {
        var expected = List.of(List.of(1,1,2,0,0,2), List.of(1,2,3,0,0,3),
                List.of(2,3,3,0,0,4), List.of(3,3,4,0,0,5));
        for (DieColor color : DieColor.values()) {
            for (int face = 0; face < 6; face++) {
                var die = color.roll(sequence(face));
                assertEquals(expected.get(color.ordinal()).get(face), die.value());
                assertEquals(face == 5, die.critical());
            }
        }
    }

    @Test
    void upgradesSpendFreeStepsThenThreeStepsPerToken() {
        var trial = new Trial(player, null, 0, 1, 0, 0, 0);
        trial.addWhite(3);
        player.adjustUpgrades(2);
        trial.upgrade(0, log);
        assertEquals(2, player.view().upgrades());
        trial.upgrade(0, log);
        trial.upgrade(0, log);
        assertThrows(GameRule.class, () -> trial.upgrade(0, log));
        assertEquals(1, trial.view().upgradeSteps());
        trial.upgrade(1, log);
        trial.upgrade(2, log);
        assertEquals(0, player.view().upgrades());
        assertEquals(2, trial.view().upgradeSteps());
        assertEquals(List.of(DieColor.BLACK, DieColor.YELLOW, DieColor.YELLOW),
                trial.view().pool().stream().map(DieColor.Die::color).toList());
    }

    @Test
    void rerollsAcceptNonzeroDiceConsumeOneAndResolveOnlySurvivingCriticals() {
        var trial = new Trial(player, 8, 1, 0, 1, 1, 1);
        player.adjustRerolls(1);
        trial.roll(sequence(3,4,5), log);
        assertEquals(Trial.Phase.FAILED, trial.view().phase());
        assertEquals(5, trial.view().total());
        assertThrows(GameRule.class, () -> trial.reroll(2, sequence(1), log));
        assertEquals(1, trial.view().freeRerolls());
        trial.reroll(1, sequence(3), log);
        assertEquals(1, player.view().rerolls());
        assertEquals(0, trial.view().freeRerolls());
        assertEquals(Trial.Phase.FAILED, trial.view().phase());
        trial.reroll(0, sequence(5,5,4,0), log);
        assertEquals(0, player.view().rerolls());
        assertEquals(12, trial.view().total());
        assertEquals("Erfolg", trial.outcome());
        assertEquals(List.of(3,0,1), trial.view().bonus().stream().map(DieColor.Die::value).toList());
        assertThrows(GameRule.class, () -> trial.reroll(0, sequence(0), log));
    }

    @Test
    void secondZeroFromRerollCausesFailureUntilPoolIsRerolledAgain() {
        var trial = new Trial(player, 2, 2, 0, 2, 0, 0);
        trial.roll(sequence(3, 1), log);
        assertEquals("Erfolg", trial.outcome());

        trial.reroll(1, sequence(4), log);
        assertEquals(Trial.Phase.FAILED, trial.view().phase());
        assertEquals("Fehlschlag", trial.outcome());

        trial.reroll(0, sequence(1), log);
        assertEquals(Trial.Phase.RESOLVED, trial.view().phase());
        assertEquals("Erfolg", trial.outcome());
    }

    @Test
    void resolvedRollCanBeRerolledWithoutRepeatingCriticalBonuses() {
        var trial = new Trial(player, 8, 2, 0, 1, 1, 0);
        trial.roll(sequence(5, 0, 0), log);
        assertEquals(6, trial.view().total());
        trial.reroll(1, sequence(2), log);
        assertEquals(7, trial.view().total());
        assertEquals(1, trial.view().bonus().size());
        trial.reroll(1, sequence(5, 2), log);
        assertEquals(11, trial.view().total());
        assertEquals(2, trial.view().bonus().size());
        assertEquals("Erfolg", trial.outcome());
    }

    @Test
    void whiteDiceCanOnlyBeRemovedBeforeRolling() {
        var trial = new Trial(player, null, 0, 0, 1, 0, 0);
        assertThrows(GameRule.class, trial::removeWhite);
        trial.addWhite(2);
        trial.removeWhite();
        assertEquals(List.of(DieColor.YELLOW, DieColor.WHITE),
                trial.view().pool().stream().map(DieColor.Die::color).toList());
        trial.roll(sequence(0, 0), log);
        assertThrows(GameRule.class, trial::removeWhite);
    }

    @Test
    void bonusDiceCanBeRerolledAndNewCriticalsTriggerBonusWaves() {
        var trial = new Trial(player, 8, 2, 0, 1, 0, 0);
        trial.roll(sequence(5, 0), log);
        trial.rerollBonus(0, sequence(5, 2), log);
        assertEquals(9, trial.view().total());
        assertEquals("Erfolg", trial.outcome());
        assertThrows(GameRule.class, () -> trial.rerollBonus(0, sequence(0), log));
        assertEquals(1, trial.view().freeRerolls());
        trial.rerollBonus(1, sequence(3), log);
        assertEquals(6, trial.view().total());
        assertEquals(Trial.Phase.RESOLVED, trial.view().phase());
    }

    @Test
    void bonusZerosNeverCauseFailureAndTargetIsCheckedAfterBonus() {
        var trial = new Trial(player, 9, 0, 0, 1, 1, 0);
        trial.roll(sequence(5,5,3,4), log);
        assertEquals(Trial.Phase.RESOLVED, trial.view().phase());
        assertEquals(7, trial.view().total());
        assertEquals("Zielstärke verfehlt", trial.outcome());
        assertEquals(List.of(DieColor.YELLOW, DieColor.RED),
                trial.view().bonus().stream().map(DieColor.Die::color).toList());
    }

    @Test
    void cannotRollEmptyPoolOrSpendMissingTokens() {
        var trial = new Trial(player, null, 0, 0, 0, 0, 0);
        assertThrows(GameRule.class, () -> trial.roll(sequence(), log));
        trial.addWhite(2);
        assertThrows(GameRule.class, () -> trial.upgrade(0, log));
        trial.roll(sequence(3,4), log);
        assertThrows(GameRule.class, () -> trial.reroll(0, sequence(0), log));
        assertEquals(0, trial.view().total());
    }

    static RandomGenerator sequence(Integer... faces) {
        var queue = new ArrayDeque<>(Arrays.asList(faces));
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new AssertionError("Unexpected random operation");
            }

            @Override
            public int nextInt(int bound) {
                assertEquals(6, bound);
                return queue.remove();
            }
        };
    }
}
