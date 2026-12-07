package de.agiehl;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
final class GameTables {
    private static final int CODE_COUNT = 10_000;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Game> games = new HashMap<>();

    synchronized String create(String session) {
        GameRule.require(games.size() < CODE_COUNT, "Alle Spielcodes sind vergeben.");
        int number = random.nextInt(CODE_COUNT);
        String code;
        do {
            code = String.format(Locale.ROOT, "%04d", number);
            number = (number + 1) % CODE_COUNT;
        } while (games.containsKey(code));
        games.put(code, new Game(session, random));
        return code;
    }

    synchronized Game get(String code) {
        Game game = games.get(code);
        if (game == null) {
            throw new GameRule(HttpStatus.NOT_FOUND, "Zu diesem Code gibt es keinen Spieltisch.");
        }
        return game;
    }
}
