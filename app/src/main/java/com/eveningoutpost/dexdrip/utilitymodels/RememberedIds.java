package com.eveningoutpost.dexdrip.utilitymodels;

import java.util.Arrays;
import java.util.LinkedHashSet;

/**
 * A small set of ids that survives a restart. The oldest are dropped once the limit is passed.
 */
public class RememberedIds {

    private static final String SEPARATOR = "\n";

    private final String storeName;
    private final int limit;
    private LinkedHashSet<String> ids;

    public RememberedIds(final String storeName, final int limit) {
        this.storeName = storeName;
        this.limit = limit;
    }

    public synchronized boolean contains(final String id) {
        return id != null && load().contains(id);
    }

    public synchronized void add(final String id) {
        if (id == null || id.isEmpty() || !load().add(id)) return;
        while (ids.size() > limit) {
            ids.remove(ids.iterator().next());
        }
        PersistentStore.setString(storeName, String.join(SEPARATOR, ids));
    }

    public synchronized void clear() {
        ids = new LinkedHashSet<>();
        PersistentStore.setString(storeName, "");
    }

    private LinkedHashSet<String> load() {
        if (ids == null) {
            ids = new LinkedHashSet<>();
            final String stored = PersistentStore.getString(storeName);
            if (!stored.isEmpty()) ids.addAll(Arrays.asList(stored.split(SEPARATOR)));
        }
        return ids;
    }
}
