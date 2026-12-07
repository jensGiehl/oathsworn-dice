package de.agiehl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import de.agiehl.DieColor.Die;

final class Trial {
    enum Phase { PREPARING, FAILED, RESOLVED }

    final Player player;
    private final Integer target;
    private int freeRerolls;
    private int upgradeSteps;
    private final List<Die> pool = new ArrayList<>();
    private final List<Die> bonus = new ArrayList<>();
    private final Set<Integer> resolvedCriticals = new HashSet<>();
    private final Set<Integer> resolvedBonusCriticals = new HashSet<>();
    private Phase phase = Phase.PREPARING;

    Trial(Player player, Integer target, int freeRerolls, int freeUpgrades, int yellow, int red, int black) {
        GameRule.require(target == null || target > 0, "Die Zielstärke muss positiv sein.");
        GameRule.require(freeRerolls >= 0 && freeUpgrades >= 0, "Freie Aktionen müssen mindestens 0 sein.");
        this.player = player;
        this.target = target;
        this.freeRerolls = freeRerolls;
        this.upgradeSteps = freeUpgrades;
        addDice(DieColor.YELLOW, yellow);
        addDice(DieColor.RED, red);
        addDice(DieColor.BLACK, black);
    }

    private void addDice(DieColor color, int count) {
        GameRule.require(count >= 0 && count <= 100, "Pro Eingabe sind bis zu 100 Würfel möglich.");
        for (int i = 0; i < count; i++) {
            pool.add(color.blank());
        }
    }

    void addWhite(int count) {
        preparing();
        GameRule.require(count > 0, "Wähle mindestens einen Würfel.");
        addDice(DieColor.WHITE, count);
    }

    void removeWhite() {
        preparing();
        for (int i = pool.size() - 1; i >= 0; i--) {
            if (pool.get(i).color() == DieColor.WHITE) {
                pool.remove(i);
                return;
            }
        }
        GameRule.require(false, "Es gibt keinen weißen Würfel zum Entfernen.");
    }

    void upgrade(int index, Activity.Recorder log) {
        preparing();
        DieColor next = dieAt(index).color().upgrade();
        if (upgradeSteps == 0) {
            player.adjustUpgrades(-1);
            upgradeSteps = 3;
            log.note(player.name + " setzt einen Aufwertungs-Token ein (+3 Schritte).");
        }
        upgradeSteps--;
        pool.set(index, next.blank());
        log.note(player.name + " wertet Würfel " + (index + 1) + " auf " + next.label + " auf.");
    }

    void roll(RandomGenerator random, Activity.Recorder log) {
        preparing();
        GameRule.require(!pool.isEmpty(), "Füge zuerst einen Würfel hinzu.");
        pool.replaceAll(die -> die.color().roll(random));
        logRoll(log, player.name + " würfelt", pool);
        resolve(random, log);
    }

    void reroll(int index, RandomGenerator random, Activity.Recorder log) {
        reroll(pool, index, false, random, log);
    }

    void rerollBonus(int index, RandomGenerator random, Activity.Recorder log) {
        reroll(bonus, index, true, random, log);
    }

    private void reroll(List<Die> dice, int index, boolean isBonus, RandomGenerator random, Activity.Recorder log) {
        GameRule.require(phase != Phase.PREPARING, "Würfle zuerst den Würfelpool.");
        GameRule.require(index >= 0 && index < dice.size(), "Würfel nicht gefunden.");
        Die previous = dice.get(index);
        GameRule.require(!previous.critical(), "KRIT-Würfel können nicht erneut gewürfelt werden.");
        boolean free = freeRerolls > 0;
        if (free) {
            freeRerolls--;
        } else {
            player.adjustRerolls(-1);
        }
        Die replacement = previous.color().roll(random);
        dice.set(index, replacement);
        logRoll(log, player.name + " wiederholt " + (isBonus ? "Bonuswürfel " : "Würfel ") + (index + 1) + " (" + previous.describe()
                + ", " + (free ? "freier Re-Roll" : "1 Re-Roll-Token") + ")", List.of(replacement));
        resolve(random, log);
    }

    private void resolve(RandomGenerator random, Activity.Recorder log) {
        if (pool.stream().filter(die -> die.value() == 0).count() >= 2) {
            phase = Phase.FAILED;
            log.note("Fehlschlag durch mindestens zwei Nullen. Gesamtwert " + total() + ".");
            return;
        }
        List<Die> wave = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            if (pool.get(i).critical() && resolvedCriticals.add(i)) {
                wave.add(pool.get(i));
            }
        }
        for (int i = 0; i < bonus.size(); i++) {
            if (bonus.get(i).critical() && resolvedBonusCriticals.add(i)) {
                wave.add(bonus.get(i));
            }
        }
        while (true) {
            wave = wave.stream().filter(Die::critical).map(die -> die.color().roll(random)).toList();
            if (wave.isEmpty()) {
                break;
            }
            for (Die die : wave) {
                if (die.critical()) {
                    resolvedBonusCriticals.add(bonus.size());
                }
                bonus.add(die);
            }
            logRoll(log, "KRIT-Bonus für " + player.name, wave);
        }
        phase = Phase.RESOLVED;
        log.note(outcome() + " · Gesamtwert " + total() + (target == null ? "." : " bei Zielstärke " + target + "."));
    }

    private void logRoll(Activity.Recorder log, String title, List<Die> dice) {
        String results = dice.stream().map(Die::describe).collect(Collectors.joining(", "));
        log.record(title + " mit " + results + ".", List.copyOf(dice));
    }

    private void preparing() {
        GameRule.require(phase == Phase.PREPARING, "Der Würfelpool wurde bereits geworfen.");
    }

    private Die dieAt(int index) {
        GameRule.require(index >= 0 && index < pool.size(), "Würfel nicht gefunden.");
        return pool.get(index);
    }

    private long total() {
        return pool.stream().filter(d -> d.value() != null).mapToLong(Die::value).sum()
                + bonus.stream().mapToLong(Die::value).sum();
    }

    String outcome() {
        return switch (phase) {
            case PREPARING -> "In Vorbereitung";
            case FAILED -> "Fehlschlag";
            case RESOLVED -> target == null || total() >= target ? "Erfolg" : "Zielstärke verfehlt";
        };
    }

    View view() {
        return new View(player.id, player.name, phase, target, freeRerolls, upgradeSteps,
                List.copyOf(pool), List.copyOf(bonus), total(), outcome());
    }

    record View(UUID playerId, String name, Phase phase, Integer target, int freeRerolls, int upgradeSteps,
                List<Die> pool, List<Die> bonus, long total, String outcome) {}
}
