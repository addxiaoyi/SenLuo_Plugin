package net.kaleidoscope.deco;

import net.kaleidoscope.series.ItemIds;
import java.util.List;

public record DecoRule(List<String> inputs, boolean wand, int sneak, String target, List<String> sounds,
                       boolean pending, boolean consume, List<String> drops, Eat eat, List<String> gives, Tick tick, int dispose) {
    public record Cue(int tick, List<String> sounds) {
        public Cue { sounds = sounds == null ? List.of() : List.copyOf(sounds); sounds.forEach(ItemIds::require); }
    }
    /** Continuous state behavior from the source tick functions: particles, a model float cycle and a timed finish. */
    public record Tick(String particle, double chance, List<Double> offset, double spread, int count,
                       int cycle, int duration, List<Cue> cues, String finish) {
        public Tick {
            offset = offset == null ? List.of(0.0, 0.0, 0.0) : List.copyOf(offset);
            cues = cues == null ? List.of() : List.copyOf(cues);
            if (finish == null) finish = "";
            if (!finish.isEmpty()) ItemIds.require(finish);
        }
    }
    public record Sound(String sound, String category, double volume, double chance) {}
    public record Effect(String effect, int seconds, int amplifier, boolean hideParticles, double chance) {}
    public record Advancement(String advancement, String criterion, List<String> requiresEffects) {}
    /** Meal function data: sounds, potion effects with chances, and parsed advancements kept for a later batch. */
    public record Eat(List<Sound> sounds, List<Effect> effects, List<Advancement> advancements) {
        public Eat {
            sounds = sounds == null ? List.of() : List.copyOf(sounds);
            effects = effects == null ? List.of() : List.copyOf(effects);
            advancements = advancements == null ? List.of() : List.copyOf(advancements);
            for (Sound sound : sounds) ItemIds.require(sound.sound());
            for (Effect effect : effects) ItemIds.require(effect.effect());
        }
    }

    public DecoRule(List<String> inputs, boolean wand, int sneak, String target, List<String> sounds,
                    boolean pending, boolean consume, List<String> drops) {
        this(inputs, wand, sneak, target, sounds, pending, consume, drops, null, List.of(), null, 0);
    }

    public DecoRule {
        inputs = List.copyOf(inputs); sounds = List.copyOf(sounds);
        drops = drops == null ? List.of() : List.copyOf(drops);
        gives = gives == null ? List.of() : List.copyOf(gives);
        gives.forEach(ItemIds::require);
        if (sneak < -1 || sneak > 1 || target == null) throw new IllegalArgumentException("Invalid Deco rule");
        if ((consume || !drops.isEmpty()) && (pending || target.isEmpty() || inputs.isEmpty()
                || wand || consume && !drops.isEmpty())) {
            throw new IllegalArgumentException("Invalid Deco material transition");
        }
        if (!target.isEmpty()) ItemIds.require(target);
        for (String input : inputs) if (!input.equals("*")) ItemIds.require(input.startsWith("#") ? input.substring(1) : input);
        sounds.forEach(ItemIds::require);
        drops.forEach(ItemIds::require);
    }

    DecoRule(List<String> inputs, boolean wand, int sneak, String target, List<String> sounds, boolean pending) {
        this(inputs, wand, sneak, target, sounds, pending, false, List.of(), null, List.of(), null, 0);
    }

    boolean matches(String held, boolean sneaking, java.util.function.Predicate<String> tag) {
        if (sneak != -1 && (sneak == 1) != sneaking) return false;
        if (wand && !held.equals("kaleidoscope_deco:state_tool")) return false;
        return inputs.isEmpty() || inputs.stream().anyMatch(input -> input.equals(held)
                || input.equals("*") && !held.equals("minecraft:air") || input.startsWith("#") && tag.test(input.substring(1)));
    }
}
