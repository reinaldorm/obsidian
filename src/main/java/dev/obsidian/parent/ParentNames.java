package dev.obsidian.parent;

import java.util.Collection;

/** Default names for null tracks ("Null 1", "Null 2", ...). */
public final class ParentNames {

    public static final String NULL = "Null";

    private ParentNames() {
    }

    /** The first "Null N" (N from 1) that no track uses yet. */
    public static String nextNullName(Collection<String> taken) {
        for (int n = 1; ; n++) {
            String name = NULL + " " + n;
            if (!taken.contains(name)) {
                return name;
            }
        }
    }
}
