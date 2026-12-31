package forge.game.ability.effects;

import java.util.List;

import forge.game.ability.AbilityUtils;
import forge.game.ability.SpellAbilityEffect;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.staticability.StaticAbilityCantAttackBlock;
import forge.util.Localizer;

public class CamouflageEffect extends SpellAbilityEffect {

    private void randomizeBlockers(SpellAbility sa, Combat combat, Player declarer, Player defender, List<Card> attackers, List<CardCollection> blockerPiles) {
        CardLists.shuffle(attackers);
        for (int i = 0; i < attackers.size(); i++) {
            final Card attacker = attackers.get(i);
            CardCollection blockers = blockerPiles.get(i);

            // Remove all illegal blockers first
            for (int j = blockers.size() - 1; j >= 0; j--) {
                final Card blocker = blockers.get(j);
                if (!CombatUtil.canBlock(attacker, blocker, combat)) {
                    blockers.remove(j);
                }
            }

            if (blockers.size() < CombatUtil.getMinNumBlockersForAttacker(attacker, defender)) {
                // If not enough remaining creatures to block, don't add them as blocker
                continue;
            }

            if (StaticAbilityCantAttackBlock.getMinMaxBlocker(attacker, defender).getRight() < blockers.size()) {
                // If no more than one creature can block, order the player to choose one to block
                Card chosen = declarer.getController().chooseCardsForEffect(blockers, sa,
                    Localizer.getInstance().getMessage("lblChooseBlockerForAttacker", attacker.toString()), 1, 1, false, null).get(0);
                combat.addBlocker(attacker, chosen);
                continue;
            }

            // Add all remaning blockers normally
            for (final Card blocker : blockers) {
                combat.addBlocker(attacker, blocker);
            }
        }
    }

    @Override
    public void resolve(SpellAbility sa) {
        Card hostCard = sa.getHostCard();
        Player declarer = getDefinedPlayersOrTargeted(sa).get(0);
        Player defender = AbilityUtils.getDefinedPlayers(hostCard, sa.getParam("Defender"), sa).get(0);
        Combat combat = hostCard.getGame().getCombat();
        List<Card> attackers = combat.getAttackers();
        // remove all blockers that can't block
        CardCollection pool = new CardCollection(defender.getCreaturesInPlay());
        pool.removeIf(blocker -> !CombatUtil.canBlock(blocker));
        List<CardCollection> blockerPiles = declarer.getController().chooseCamouflagePiles(sa, defender, combat, pool);

        randomizeBlockers(sa, combat, declarer, defender, attackers, blockerPiles);
    }

}
