package net.nostalgica.reveritas.memory;

import com.google.common.collect.ImmutableMap;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class InheritedNames extends AbstractMap<String, String> {
    private final Map<String, String> parent, own;
    private final int size;

    private InheritedNames(Map<String, String> parent, Map<String, String> own, int size) {
        this.parent = parent;
        this.own = own;
        this.size = size;
    }

    static InheritedNames split(Map<String, String> table, Map<String, String> parent) {
        if (!table.keySet().containsAll(parent.keySet())) return null;
        ImmutableMap.Builder<String, String> own = ImmutableMap.builder();
        table.forEach((from, to) -> {
            if (!to.equals(parent.get(from))) own.put(from, to);
        });
        return new InheritedNames(parent, own.build(), table.size());
    }

    @Override
    public String get(Object name) {
        String found = this.own.get(name);
        return found == null ? this.parent.get(name) : found;
    }

    @Override
    public boolean containsKey(Object name) {
        return get(name) != null;
    }

    @Override
    public int size() {
        return this.size;
    }

    @Override
    public Set<Entry<String, String>> entrySet() {
        Map<String, String> all = new HashMap<>(this.parent);
        all.putAll(this.own);
        return Collections.unmodifiableMap(all).entrySet();
    }
}
