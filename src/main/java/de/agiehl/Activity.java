package de.agiehl;

import java.time.Instant;
import java.util.List;

import de.agiehl.DieColor.Die;

record Activity(long id, Instant time, String message, List<Die> roll) {
    interface Recorder {
        void record(String message, List<Die> roll);

        default void note(String message) {
            record(message, List.of());
        }
    }
}
