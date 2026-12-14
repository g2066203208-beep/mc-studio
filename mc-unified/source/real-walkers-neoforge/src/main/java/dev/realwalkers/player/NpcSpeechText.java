package dev.realwalkers.player;

import java.util.Optional;

final class NpcSpeechText {
    private NpcSpeechText() {}

    static Optional<String> normalize(String input, int limit) {
        if (input == null || limit < 1 || input.length() > limit * 2
                || input.codePoints().anyMatch(c -> Character.isISOControl(c)
                  || Character.getType(c) == Character.FORMAT
                  || Character.getType(c) == Character.SURROGATE
                  || Character.getType(c) == Character.LINE_SEPARATOR
                  || Character.getType(c) == Character.PARAGRAPH_SEPARATOR)) {
            return Optional.empty();
        }
        String plain = input.strip();
        return plain.isEmpty() || plain.codePointCount(0, plain.length()) > limit
                ? Optional.empty() : Optional.of(plain);
    }
}
