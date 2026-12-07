package de.agiehl;

import java.util.ArrayList;
import java.util.List;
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
        GameRule.require(phase == Phase.FAILED, "Ein Re-Roll ist nur bei mindestens zwei Nullen möglich.");
        Die previous = dieAt(index);
        boolean free = freeRerolls > 0;
        if (free) {
            freeRerolls--;
        } else {
            player.adjustRerolls(-1);
        }
        Die replacement = previous.color().roll(random);
        pool.set(index, replacement);
        logRoll(log, player.name + " wiederholt Würfel " + (index + 1) + " (" + previous.describe()
                + ", " + (free ? "freier Re-Roll" : "1 Re-Roll-Token") + ")", List.of(replacement));
        resolve(random, log);
    }

    private void resolve(RandomGenerator random, Activity.Recorder log) {
        if (pool.stream().filter(die -> die.value() == 0).count() >= 2) {
            phase = Phase.FAILED;
            log.note("Fehlschlag durch mindestens zwei Nullen. Gesamtwert " + total() + ".");
            return;
        }
        List<Die> wave = pool;
        while (true) {
            wave = wave.stream().filter(Die::critical).map(die -> die.color().roll(random)).toList();
            if (wave.isEmpty()) {
                break;
            }
            bonus.addAll(wave);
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
