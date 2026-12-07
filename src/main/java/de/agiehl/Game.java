package de.agiehl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

final class Game {
    private final String adminSession;
    private final Map<String, Player> seats = new LinkedHashMap<>();
    private final List<Activity> history = new ArrayList<>();
    private final RandomGenerator random;
    private Trial trial;

    Game(String adminSession, RandomGenerator random) {
        this.adminSession = adminSession;
        this.random = random;
        record("Die Spielleitung hat den Tisch eröffnet.", List.of());
    }

    synchronized void join(String session, String rawName) {
        if (isMember(session)) {
            return;
        }
        String name = rawName == null ? "" : rawName.strip();
        GameRule.require(!name.isEmpty() && name.length() <= 40, "Bitte gib einen Namen mit 1 bis 40 Zeichen ein.");
        seats.put(session, new Player(name));
        record(name + " tritt mit 6 Lebenspunkten bei.", List.of());
        notifyAll();
    }

    synchronized boolean isMember(String session) {
        return adminSession.equals(session) || seats.containsKey(session);
    }

    synchronized View state(String session, int after, boolean wait) throws InterruptedException {
        GameRule.authorize(isMember(session));
        if (wait && after == history.size()) {
            wait(20_000);
        }
        return after == history.size() ? null : snapshot(session, after);
    }

    synchronized View act(String session, Command command) {
        GameRule.authorize(isMember(session));
        GameRule.require(command.version == history.size(), "Der Tisch hat sich geändert. Bitte versuche es erneut.");
        GameRule.require(command.action != null, "Aktion fehlt.");
        switch (command.action) {
            case HEALTH, REROLL_TOKEN, UPGRADE_TOKEN -> {
                GameRule.authorize(adminSession.equals(session));
                adjust(player(command.playerId), command.action, command.amount);
            }
            case START -> {
                GameRule.authorize(adminSession.equals(session));
                GameRule.require(trial == null, "Es läuft bereits eine Probe.");
                Player player = player(command.playerId);
                trial = new Trial(player, command.target, command.freeRerolls, command.freeUpgrades,
                        command.yellow, command.red, command.black);
                note("Probe für " + player.name + " eröffnet"
                        + (command.target == null ? "" : " · Zielstärke " + command.target)
                        + " · Freie Re-Rolls " + command.freeRerolls + " · Freie Aufwertungen " + command.freeUpgrades
                        + " · Gelb " + command.yellow + ", Rot " + command.red + ", Schwarz " + command.black + ".");
            }
            case FINISH -> {
                GameRule.authorize(adminSession.equals(session));
                requireTrial();
                note("Die Spielleitung beendet die Probe für " + trial.player.name + " · " + trial.outcome() + ".");
                trial = null;
            }
            case WHITE -> {
                ownedTrial(session).addWhite(command.amount);
                String dice = command.amount == 1 ? "einen weißen Würfel" : command.amount + " weiße Würfel";
                note(trial.player.name + " fügt " + dice + " hinzu.");
            }
            case REMOVE_WHITE -> {
                ownedTrial(session).removeWhite();
                note(trial.player.name + " entfernt einen weißen Würfel.");
            }
            case UPGRADE -> ownedTrial(session).upgrade(command.index, this::record);
            case ROLL -> ownedTrial(session).roll(random, this::record);
            case REROLL -> ownedTrial(session).reroll(command.index, random, this::record);
            case REROLL_BONUS -> ownedTrial(session).rerollBonus(command.index, random, this::record);
        }
        notifyAll();
        return snapshot(session, command.version);
    }

    private void adjust(Player player, Action action, int amount) {
        GameRule.require(amount == -1 || amount == 1, "Wähle einen Schritt von +1 oder −1.");
        String stat = switch (action) {
            case HEALTH -> {
                player.adjustHealth(amount);
                yield "Lebenspunkte";
            }
            case REROLL_TOKEN -> {
                player.adjustRerolls(amount);
                yield "Re-Roll-Token";
            }
            case UPGRADE_TOKEN -> {
                player.adjustUpgrades(amount);
                yield "Aufwertungs-Token";
            }
            default -> throw new IllegalStateException();
        };
        note(player.name + " · " + stat + " " + (amount > 0 ? "+1" : "−1") + ".");
    }

    private Player player(UUID id) {
        return seats.values().stream().filter(p -> p.id.equals(id)).findFirst()
                .orElseThrow(() -> new GameRule(org.springframework.http.HttpStatus.BAD_REQUEST, "Spieler nicht gefunden."));
    }

    private void requireTrial() {
        GameRule.require(trial != null, "Es läuft keine Probe.");
    }

    private Trial ownedTrial(String session) {
        requireTrial();
        GameRule.authorize(trial.player == seats.get(session));
        return trial;
    }

    private void note(String message) {
        record(message, List.of());
    }

    private void record(String message, List<DieColor.Die> roll) {
        history.add(new Activity(history.size() + 1L, Instant.now(), message, roll));
    }

    private View snapshot(String session, int after) {
        Player me = seats.get(session);
        int start = after >= 0 && after <= history.size() ? after : 0;
        return new View(history.size(), adminSession.equals(session), me == null ? null : me.id,
                seats.values().stream().map(Player::view).toList(), trial == null ? null : trial.view(),
                List.copyOf(history.subList(start, history.size())));
    }

    enum Action { HEALTH, REROLL_TOKEN, UPGRADE_TOKEN, START, FINISH, WHITE, REMOVE_WHITE, UPGRADE, ROLL, REROLL, REROLL_BONUS }

    record Command(int version, Action action, UUID playerId, int amount, int index, Integer target,
                   int freeRerolls, int freeUpgrades, int yellow, int red, int black) {}

    record View(int version, boolean admin, UUID me, List<Player.View> players, Trial.View trial, List<Activity> history) {}
}
