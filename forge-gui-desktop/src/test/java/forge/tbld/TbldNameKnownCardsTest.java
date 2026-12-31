package forge.tbld;

import forge.ai.AiCardMemory;
import forge.ai.ComputerUtilCard;
import forge.ai.PlayerControllerAi;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-31: TumbleBot doesn't look at hidden cards or decklists when it names a card, and the cards that name one are marked. */
public class TbldNameKnownCardsTest extends TbldCardTest {

    private static final String[] MARKED = {"Triton Meddler", "Nevermore", "Esper Ascendancy", "Aetherspec Goggles", "Memoricide",
            "Dispossess", "Infinite Obliteration", "Love Lost", "Kirishikis Command", "Cabal Therapist", "Invasive Therapy",
            "Psychic Assault", "Stinky Bog"};

    private String meddlerNames() {
        final Card meddler = hand("Triton Meddler", me);
        final SpellAbility naming = meddler.getReplacementEffects().get(0).getOverridingAbility();
        naming.setActivatingPlayer(me);
        return new PlayerControllerAi(game, me, me.getLobbyPlayer()).chooseCardName(naming, f -> true, "Card.nonLand", "");
    }

    @Test
    public void onlyCardsTheOpponentHasShownAreNamed() {
        newGame();
        final Card held = hand("Overclock", opp);
        final String blind = meddlerNames();
        for (final ZoneType hidden : new ZoneType[] {ZoneType.Hand, ZoneType.Library}) {
            AssertJUnit.assertFalse("named " + blind + ", a hidden card in " + hidden,
                    opp.getCardsIn(hidden).anyMatch(c -> c.getName().equals(blind)));
        }
        grave("Back to Roots", opp);
        AssertJUnit.assertEquals("Back to Roots", meddlerNames());

        // a card revealed from the hand comes first
        final PlayerControllerAi ai = new PlayerControllerAi(game, me, me.getLobbyPlayer());
        final forge.game.player.PlayerController before = me.getController();
        me.dangerouslySetController(ai);
        try {
            AiCardMemory.rememberCard(me, held, AiCardMemory.MemorySet.REVEALED_CARDS);
            final Card meddler = hand("Triton Meddler", me);
            final SpellAbility naming = meddler.getReplacementEffects().get(0).getOverridingAbility();
            naming.setActivatingPlayer(me);
            AssertJUnit.assertEquals("Overclock", ai.chooseCardName(naming, f -> true, "Card.nonLand", ""));
        } finally {
            me.dangerouslySetController(before);
        }
    }

    @Test
    public void runedHaloAndTibaltsCommandNameOnlyShownCards() {
        newGame();
        hand("Overclock", opp);
        creature("Alpha Myr", me);
        final PlayerControllerAi ai = new PlayerControllerAi(game, me, me.getLobbyPlayer());
        for (final String name : new String[] {"Runed Halo", "Tibalts Command"}) {
            final Card card = hand(name, me);
            SpellAbility naming = null;
            if ("Runed Halo".equals(name)) {
                naming = card.getReplacementEffects().get(0).getOverridingAbility();
            } else {
                naming = forge.game.ability.AbilityFactory.getAbility(card.getSVar("DBName"), card);
            }
            naming.setActivatingPlayer(me);
            final String named = ai.chooseCardName(naming, f -> true, naming.getParamOrDefault("ValidCards", ""), "");
            for (final ZoneType hidden : new ZoneType[] {ZoneType.Hand, ZoneType.Library}) {
                AssertJUnit.assertFalse(name + " named " + named + ", a hidden card",
                        opp.getCardsIn(hidden).anyMatch(c -> c.getName().equals(named)));
            }
        }
    }

    @Test
    public void theseCardsAreMarkedAsNotUsedWell() {
        newGame();
        for (final String name : MARKED) {
            AssertJUnit.assertTrue(name, ComputerUtilCard.isCardRemAIDeck(hand(name, me)));
        }
    }
}
