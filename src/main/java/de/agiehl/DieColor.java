package de.agiehl;

import java.util.random.RandomGenerator;

enum DieColor {
    WHITE("Weiß", 1, 1, 2, 0, 0, 2),
    YELLOW("Gelb", 1, 2, 3, 0, 0, 3),
    RED("Rot", 2, 3, 3, 0, 0, 4),
    BLACK("Schwarz", 3, 3, 4, 0, 0, 5);

    final String label;
    private final int[] faces;

    DieColor(String label, int... faces) {
        this.label = label;
        this.faces = faces;
    }

    DieColor upgrade() {
        GameRule.require(this != BLACK, "Schwarz ist bereits die höchste Stufe.");
        return values()[ordinal() + 1];
    }

    Die roll(RandomGenerator random) {
        int face = random.nextInt(faces.length);
        return new Die(this, faces[face], face == 5);
    }

    Die blank() {
        return new Die(this, null, false);
    }

    record Die(DieColor color, Integer value, boolean critical) {
        String describe() {
            return color.label + " " + value + (critical ? " KRIT" : "");
        }
    }
}
