package io.github.pako25.towerWars.application.skill;

import io.github.pako25.towerWars.content.skill.BuiltinSkillBehaviors;
import io.github.pako25.towerWars.content.skill.SkillBehavior;
import io.github.pako25.towerWars.domain.skill.SkillDefinition;
import io.github.pako25.towerWars.domain.skill.SkillRegistry;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Dispatches cast/tick/cleanup by {@code SkillDefinition.behaviorId()}. */
public final class SkillBehaviorDispatcher {

    private final Map<String, SkillBehavior> behaviors = new LinkedHashMap<>();

    public SkillBehaviorDispatcher() {
        for (String id : BuiltinSkillBehaviors.ids()) {
            behaviors.put(id, BuiltinSkillBehaviors.get(id));
        }
    }

    public void register(String behaviorId, SkillBehavior behavior) {
        if (behaviorId != null && behavior != null) behaviors.put(behaviorId, behavior);
    }

    public SkillBehavior get(String behaviorId) {
        return behaviors.getOrDefault(behaviorId, SkillBehavior.NONE);
    }

    /** Built-in behaviours are ticked by their stateful collaborators; extensions get a tick. */
    public void tickExtensions(SkillContexts contexts) {
        if (contexts == null) return;
        for (String behaviorId : behaviors.keySet()) {
            if (BuiltinSkillBehaviors.ids().contains(behaviorId)) continue;
            behaviors.get(behaviorId).tick(contexts.tick());
        }
    }

    /** Invokes cleanup once per distinct behaviour used by the registry. */
    public void cleanupAll(SkillRegistry registry, SkillContexts contexts, String reason) {
        if (contexts == null) return;
        Set<SkillBehavior> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (SkillDefinition def : registry.all()) {
            SkillBehavior behavior = behaviors.get(def.behaviorId());
            if (behavior != null && seen.add(behavior)) behavior.cleanup(contexts.cleanup(reason));
        }
    }
}
