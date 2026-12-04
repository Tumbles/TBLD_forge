package forge.game.tbld;

import java.util.Collections;
import java.util.List;

import com.google.common.collect.Lists;

import forge.game.Game;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.ability.AbilityUtils;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.spellability.TargetChoices;
import forge.util.MyRandom;

/**
 * TBLD Curse of Uncertainty: "If enchanted player would choose one or more targets, those targets are chosen at
 * random instead." The curse gives the enchanted player the keyword {@link #KEYWORD}. When a spell or ability that
 * player controls goes on the stack ({@code MagicStack.add}), each of its targeting parts keeps the number of targets
 * chosen, but the targets themselves are replaced with legal targets picked at random. Copies keep their targets.
 */
public final class TbldRandomTargets {
    public static final String KEYWORD = "TbldRandomTargets";

    private TbldRandomTargets() {
    }

    public static void apply(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer();
        if (p == null || sa.isCopied() || !p.hasKeyword(KEYWORD)) {
            return;
        }
        final Game game = p.getGame();
        for (SpellAbility part = sa; part != null; part = part.getSubAbility()) {
            if (!part.usesTargeting()) {
                continue;
            }
            final int n = Math.max(part.getTargets().size(), part.getMinTargets());
            if (n == 0) {
                continue;
            }
            final List<GameObject> candidates = Lists.newArrayList();
            final List<GameEntity> entities = part.getTargetRestrictions().getAllCandidates(part);
            part.resetTargets();
            candidates.addAll(entities);
            for (final SpellAbilityStackInstance si : game.getStack()) {
                if (si.getSpellAbility() != sa && part.canTarget(si.getSpellAbility())) {
                    candidates.add(si.getSpellAbility());
                }
            }
            Collections.shuffle(candidates, MyRandom.getRandom());
            for (final GameObject o : candidates) {
                if (part.getTargets().size() >= n) {
                    break;
                }
                if (part.canTarget(o)) {
                    part.getTargets().add(o);
                }
            }
            if (part.isDividedAsYouChoose() && !part.getTargets().isEmpty()) {
                final int total = AbilityUtils.calculateAmount(part.getHostCard(), part.getParam("DividedAsYouChoose"), part);
                final TargetChoices tc = part.getTargets();
                final int k = tc.size();
                int i = 0;
                for (final GameObject t : tc) {
                    part.addDividedAllocation(t, total / k + (i++ == 0 ? total % k : 0));
                }
            }
            game.getGameLog().add(forge.game.GameLogEntryType.STACK_ADD,
                    p + "'s targets are chosen at random: " + part.getTargets());
        }
    }
}
