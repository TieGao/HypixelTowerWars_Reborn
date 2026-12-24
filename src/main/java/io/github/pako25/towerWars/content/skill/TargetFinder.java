package io.github.pako25.towerWars.content.skill;

import io.github.pako25.towerWars.domain.skill.SkillTarget;

import java.util.List;

/** Port for finding alive targets; selectors are Bukkit-free strings. */
@FunctionalInterface
public interface TargetFinder {

    List<SkillTarget> find(String selector, double x, double y, double z, double radius);
}
