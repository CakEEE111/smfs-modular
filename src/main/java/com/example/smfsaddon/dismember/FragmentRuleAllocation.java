package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.example.smfsaddon.ghost.module.GhostModuleContainer;
import com.example.smfsaddon.ghost.module.GhostModuleData;
import com.example.smfsaddon.ghost.module.GhostModuleRegistry;
import com.example.smfsaddon.ghost.module.event.GhostAttackRuleEvent;
import com.example.smfsaddon.ghost.module.impl.CrossingModule;
import com.example.smfsaddon.ghost.module.impl.NativeGhostRuleModule;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class FragmentRuleAllocation {
    private static final Rule SOURCE = new Rule(null, null);

    private FragmentRuleAllocation() {
    }

    static void assign(LivingEntity source, long seed, GhostFragmentEntity first, GhostFragmentEntity second) {
        NbtCompound rules = first.ruleSnapshot();
        GhostModuleContainer modules = readModules(rules);
        List<Rule> available = new ArrayList<>();
        if (GhostFragmentRules.hasSourceRule(source, first.appearance().getString("Type"))) available.add(SOURCE);
        for (GhostModuleData data : modules.all()) available.addAll(rulesOf(data));

        Random random = new Random(seed);
        Collections.shuffle(available, random);
        Set<Rule> firstRules = new HashSet<>();
        Set<Rule> secondRules = new HashSet<>();
        boolean giveToFirst = random.nextBoolean();
        for (Rule rule : available) {
            (giveToFirst ? firstRules : secondRules).add(rule);
            giveToFirst = !giveToFirst;
        }
        first.setRuleSnapshot(allocatedRules(rules, firstRules));
        second.setRuleSnapshot(allocatedRules(rules, secondRules));
    }

    private static List<Rule> rulesOf(GhostModuleData data) {
        Identifier id = data.moduleId();
        if (CrossingModule.ID.equals(id)) {
            return CrossingModule.types(data).stream().distinct().map(type -> new Rule(id, type.toString())).toList();
        }
        if (NativeGhostRuleModule.ID.equals(id)) {
            return NativeGhostRuleModule.boundTypes(data).stream().distinct().map(type -> new Rule(id, type)).toList();
        }
        var module = GhostModuleRegistry.get(id);
        if (module != null && module.rules().stream().anyMatch(rule -> rule.supports(GhostAttackRuleEvent.ID))) {
            return List.of(new Rule(id, null));
        }
        return List.of();
    }

    private static NbtCompound allocatedRules(NbtCompound original, Set<Rule> assigned) {
        NbtCompound rules = original.copy();
        GhostModuleContainer modules = readModules(original);
        for (GhostModuleData data : List.copyOf(modules.all())) {
            Identifier id = data.moduleId();
            List<Rule> candidates = rulesOf(data);
            if (candidates.isEmpty()) continue;
            List<Rule> retained = candidates.stream().filter(assigned::contains).toList();
            if (retained.isEmpty()) {
                modules.remove(id);
            } else if (CrossingModule.ID.equals(id)) {
                CrossingModule.setTypes(data, retained.stream().map(rule -> new Identifier(rule.type())).toList());
            } else if (NativeGhostRuleModule.ID.equals(id)) {
                NativeGhostRuleModule.setBoundTypes(data, retained.stream().map(Rule::type).toList());
            }
        }
        rules.putBoolean("SourceRule", assigned.contains(SOURCE));
        rules.putBoolean("HasAssignedRules", !assigned.isEmpty());
        rules.put("Modules", modules.writeNbt());
        return rules;
    }

    private static GhostModuleContainer readModules(NbtCompound rules) {
        GhostModuleContainer modules = new GhostModuleContainer();
        modules.readNbt(rules.getCompound("Modules"));
        return modules;
    }

    private record Rule(Identifier moduleId, String type) {
    }
}
