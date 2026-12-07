package de.agiehl;

import org.springframework.http.HttpStatus;

final class GameRule extends RuntimeException {
    final HttpStatus status;

    GameRule(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new GameRule(HttpStatus.CONFLICT, message);
        }
    }

    static void authorize(boolean condition) {
        if (!condition) {
            throw new GameRule(HttpStatus.FORBIDDEN, "Diese Aktion ist deiner Rolle nicht erlaubt.");
        }
    }
}
