package dev.obsidian.parent;

import java.util.Collection;
import java.util.concurrent.ThreadLocalRandom;

/** Short random ids that tie a parented camera to its null (tracks have no stable id of their own in Flashback). */
public final class ParentIds {

    private ParentIds() {
    }

    public static String fresh(Collection<String> taken) {
        while (true) {
            String id = "n" + Long.toString(ThreadLocalRandom.current().nextLong(1L << 40, 1L << 41), 36);
            if (!taken.contains(id)) {
                return id;
            }
        }
    }

    /** Ids are only ever produced by {@link #fresh}; anything else found in a file is ignored. */
    public static boolean valid(String id) {
        return id != null && !id.isEmpty() && id.length() <= 32 && id.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_' || c == '-');
    }
}
