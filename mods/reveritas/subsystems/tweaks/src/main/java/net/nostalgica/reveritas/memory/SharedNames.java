package net.nostalgica.reveritas.memory;

import com.google.common.collect.ImmutableMap;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;

final class SharedNames {
    private static final String[] MERGED_TABLES = {"fieldNameMaps", "methodNameMaps"};
    private static final String[] OWN_TABLES = {"rawFieldMaps", "rawMethodMaps", "fieldDescriptions"};
    private static final String[] MEMBER_NAMES = {"memberName", "memberDesc", "currentName", "currentDesc"};

    private final Map<String, String> names = new HashMap<>();
    private final Map<Map<String, String>, Map<String, String>> tables = new HashMap<>();
    private final Map<String, Class<?>> loaded;

    SharedNames(Map<String, Class<?>> loaded) {
        this.loaded = loaded;
    }

    void shareForge() throws ReflectiveOperationException {
        for (String name : OWN_TABLES) {
            for (Map.Entry<String, Map<String, String>> entry : snapshot(tables(name))) {
                Map<String, String> table = new HashMap<>(entry.getValue().size() * 4 / 3 + 1);
                entry.getValue().forEach((from, to) -> table.put(share(from), share(to)));
                entry.setValue(table);
            }
        }
        for (String name : MERGED_TABLES) {
            Map<String, Map<String, String>> all = tables(name);
            Map<String, Map<String, String>> done = new HashMap<>();
            for (Map.Entry<String, Map<String, String>> entry : snapshot(all)) entry.setValue(inherit(entry.getKey(), all, done));
        }
    }

    private static Map<String, Map<String, String>> tables(String name) throws ReflectiveOperationException {
        return Fields.read(FMLDeobfuscatingRemapper.class, name, FMLDeobfuscatingRemapper.INSTANCE);
    }

    private static List<Map.Entry<String, Map<String, String>>> snapshot(Map<String, Map<String, String>> tables) {
        return new ArrayList<>(tables.entrySet());
    }

    private Map<String, String> inherit(String owner, Map<String, Map<String, String>> all, Map<String, Map<String, String>> done) {
        Map<String, String> table = done.get(owner);
        if (table != null) return table;
        table = all.get(owner);
        if (!(table instanceof InheritedNames)) {
            table = share(table);
            String parent = parent(owner);
            Map<String, String> inherited = parent == null || !all.containsKey(parent) ? null : inherit(parent, all, done);
            if (inherited != null && inherited.equals(table)) {
                table = inherited;
            } else if (inherited != null && !inherited.isEmpty()) {
                InheritedNames split = InheritedNames.split(table, inherited);
                if (split != null) table = split;
            }
        }
        done.put(owner, table);
        return table;
    }

    private String parent(String owner) {
        FMLDeobfuscatingRemapper names = FMLDeobfuscatingRemapper.INSTANCE;
        Class<?> type = this.loaded.get(names.map(owner).replace('/', '.'));
        Class<?> parent = type == null ? null : type.getSuperclass();
        return parent == null ? null : names.unmap(parent.getName().replace('.', '/'));
    }

    private Map<String, String> share(Map<String, String> table) {
        Map<String, String> same = this.tables.get(table);
        if (same != null) return same;
        ImmutableMap.Builder<String, String> builder = ImmutableMap.builder();
        table.forEach((from, to) -> builder.put(share(from), share(to)));
        same = builder.build();
        this.tables.put(same, same);
        return same;
    }

    private String share(String name) {
        if (name == null) return null;
        String same = this.names.putIfAbsent(name, name);
        return same == null ? name : same;
    }

    void shareMixin(Collection<?> classes) throws ReflectiveOperationException {
        Class<?> type = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo");
        Class<?> member = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo$Member");
        Field[] members = {Fields.find(type, "methods"), Fields.find(type, "fields")};
        Field[] texts = new Field[MEMBER_NAMES.length];
        for (int i = 0; i < texts.length; i++) texts[i] = Fields.find(member, MEMBER_NAMES[i]);
        for (Object info : classes) {
            if (info == null) continue;
            for (Field list : members) {
                for (Object each : (Collection<?>) list.get(info)) {
                    for (Field text : texts) text.set(each, share((String) text.get(each)));
                }
            }
        }
    }
}
