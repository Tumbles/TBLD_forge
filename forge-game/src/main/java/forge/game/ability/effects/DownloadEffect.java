package forge.game.ability.effects;

import forge.game.ability.SpellAbilityEffect;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD Download: put an uploaded card from exile into its owner's hand. {@code Defined$ Self} downloads the host
 * (the special action every uploaded card has); otherwise the activating player chooses one of the uploaded cards
 * they own ({@code Optional$ True}: or none).
 */
public class DownloadEffect extends SpellAbilityEffect {

    @Override
    protected String getStackDescription(SpellAbility sa) {
        return sa.getActivatingPlayer() + " downloads an uploaded card.";
    }

    @Override
    public void resolve(SpellAbility sa) {
        final Player p = sa.getActivatingPlayer();
        Card chosen;
        if (sa.hasParam("Defined")) {
            final CardCollection defined = getDefinedCardsOrTargeted(sa);
            chosen = defined.isEmpty() ? null : defined.getFirst();
            if (chosen != null) {
                chosen = p.getGame().getCardState(chosen);
            }
        } else {
            final CardCollection valid = CardLists.filter(p.getGame().getCardsIn(ZoneType.Exile),
                    c -> c.isUploaded() && c.getOwner().equals(p));
            if (valid.isEmpty()) {
                return;
            }
            chosen = p.getController().chooseSingleEntityForEffect(valid, sa, "Choose an uploaded card to download",
                    sa.hasParam("Optional"), null);
        }
        if (chosen == null || !chosen.isUploaded()) {
            return;
        }
        final Card moved = p.download(chosen, sa);
        if (moved != null && sa.hasParam("RememberDownloaded")) {
            sa.getHostCard().addRemembered(moved);
        }
    }
}
