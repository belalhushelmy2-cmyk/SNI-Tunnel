package com.snitunnel.app;

import java.util.ArrayList;
import java.util.List;

/** Identical server profiles, ignoring the local id and the display name. */
final class ProfileDuplicates {
    private static final String[] KEYS = {"add", "port", "id", "net", "tls", "sni", "host", "path", "scy", "aid"};

    private ProfileDuplicates() { }

    static boolean same(Profile a, Profile b) {
        for (String key : KEYS)
            if (!a.value.optString(key).equals(b.value.optString(key))) return false;
        return true;
    }

    /** Old imports could reuse a local id, which made every copy look selected.
     * Keeps the first id (and the selection it carries) and reassigns the rest. */
    static boolean ensureUniqueIds(List<Profile> profiles) throws Exception {
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean changed = false;
        for (Profile p : profiles) {
            if (seen.add(p.id())) continue;
            String id = java.util.UUID.randomUUID().toString();
            p.value.put("localId", id);
            seen.add(id);
            changed = true;
        }
        return changed;
    }

    static List<Profile> unique(List<Profile> profiles) {
        List<Profile> result = new ArrayList<>();
        for (Profile p : profiles) {
            boolean duplicate = false;
            for (Profile kept : result) if (same(kept, p)) { duplicate = true; break; }
            if (!duplicate) result.add(p);
        }
        return result;
    }
}
