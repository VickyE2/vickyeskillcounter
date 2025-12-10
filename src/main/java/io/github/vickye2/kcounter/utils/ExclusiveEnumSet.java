package io.github.vickye2.kcounter.utils;

import java.util.*;

public class ExclusiveEnumSet<E extends Enum<E>> {
    private final Set<E> values;
    private final List<Set<E>> exclusiveGroups;

    public ExclusiveEnumSet(Class<E> enumClass, List<Set<E>> exclusiveGroups) {
        this.values = EnumSet.noneOf(enumClass); // correctly typed
        this.exclusiveGroups = exclusiveGroups;
    }

    /**
     * Tries to add a value. Returns true if added, false if it would violate exclusivity.
     */
    public boolean add(E value) {
        // Check if value conflicts with any current value in its group
        for (Set<E> group : exclusiveGroups) {
            if (group.contains(value)) {
                for (E v : group) {
                    if (values.contains(v)) return false; // conflict exists
                }
            }
        }
        values.add(value);
        return true;
    }

    public boolean remove(E value) {
        return values.remove(value);
    }

    public boolean contains(E value) {
        return values.contains(value);
    }

    public Set<E> getValues() {
        return Collections.unmodifiableSet(values);
    }

    @Override
    public String toString() {
        return "ExclusiveEnumSet" + values;
    }
}
