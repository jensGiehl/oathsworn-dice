package de.agiehl;

import java.util.UUID;

final class Player {
    final UUID id = UUID.randomUUID();
    final String name;
    private int health = 6;
    private int rerolls;
    private int upgrades;

    Player(String name) {
        this.name = name;
    }

    void adjustHealth(int change) {
        int next = health + change;
        GameRule.require(next >= 0 && next <= 6, "Lebenspunkte liegen zwischen 0 und 6.");
        health = next;
    }

    void adjustRerolls(int change) {
        GameRule.require((long) rerolls + change >= 0 && (long) rerolls + change <= Integer.MAX_VALUE,
                "Der Bestand an Re-Roll-Token erlaubt diese Änderung nicht.");
        rerolls += change;
    }

    void adjustUpgrades(int change) {
        GameRule.require((long) upgrades + change >= 0 && (long) upgrades + change <= Integer.MAX_VALUE,
                "Der Bestand an Aufwertungs-Token erlaubt diese Änderung nicht.");
        upgrades += change;
    }

    View view() {
        return new View(id, name, health, rerolls, upgrades);
    }

    record View(UUID id, String name, int health, int rerolls, int upgrades) {}
}
