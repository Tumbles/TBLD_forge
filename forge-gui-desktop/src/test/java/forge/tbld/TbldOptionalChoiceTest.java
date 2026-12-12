package forge.tbld;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.GameEntity;
import forge.game.ability.AbilityFactory;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.player.DelayedReveal;
import forge.game.player.Player;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.Trigger;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;
import forge.player.PlayerControllerHuman;
import forge.util.collect.FCollectionView;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A person choosing the objects of an optional effect picks them, or nothing, in one prompt: Fell Stinger's exploit
 * lists the creatures with a button for sacrificing none and is not first asked "Do you want to sacrifice?". The same
 * goes for "you may put a land card from your hand onto the battlefield", the triggered "you may exile a card from
 * your hand" and "you may have it become a copy of a creature". A controller that doesn't bundle (the AI's) still
 * decides with a question first.
 */
public class TbldOptionalChoiceTest extends AITest {

    /** A person who answers every prompt from the test and records what they were asked. */
    private static final class Person extends PlayerControllerHuman {
        /** What the person was asked to confirm. */
        final List<String> confirms = new ArrayList<>();
        /** Each choice of permanents to sacrifice: the minimum, the maximum and the choices. */
        final List<String> sacrifices = new ArrayList<>();
        /** Each choice of one card: whether it was optional, and the choices. */
        final List<String> picks = new ArrayList<>();
        /** What the person chooses; null for nothing. */
        Card choose = null;
        /** Spells a play effect cast. */
        final List<Card> cast = new ArrayList<>();
        /** Whether this controller bundles the question into the choice (a person's does; false acts as the AI's). */
        boolean bundles = true;

        Person(final Game game, final Player p) {
            super(game, p, p.getLobbyPlayer());
        }

        @Override
        public SpellAbility getAbilityToPlay(final Card hostCard, final List<SpellAbility> abilities, final forge.util.ITriggerEvent triggerEvent) {
            return abilities.get(0);
        }

        @Override
        public boolean playSaFromPlayEffect(final SpellAbility tgtSA) {
            cast.add(tgtSA.getHostCard());
            return forge.ai.ComputerUtil.playStack(tgtSA, player, getGame());
        }

        @Override
        public boolean choosingIncludesDeclining() {
            return bundles;
        }

        @Override
        public boolean confirmAction(final SpellAbility sa, final PlayerActionConfirmMode mode, final String message,
                final List<String> options, final Card cardToShow, final Map<String, Object> params) {
            confirms.add(message);
            return true;
        }

        @Override
        public boolean confirmTrigger(final WrappedAbility wrapper) {
            confirms.add("trigger of " + wrapper.getHostCard());
            return true;
        }

        @Override
        public CardCollectionView choosePermanentsToSacrifice(final SpellAbility sa, final int min, final int max,
                final CardCollectionView valid, final String message) {
            sacrifices.add(min + "-" + max + " " + valid);
            return choose != null && valid.contains(choose) ? new CardCollection(choose) : CardCollection.EMPTY;
        }

        @Override
        public Card chooseSingleCardForZoneChange(final ZoneType destination, final List<ZoneType> origin,
                final SpellAbility sa, final CardCollection fetchList, final DelayedReveal delayedReveal,
                final String selectPrompt, final boolean isOptional, final Player decider) {
            picks.add((isOptional ? "optional " : "required ") + fetchList);
            return choose != null && fetchList.contains(choose) ? choose : null;
        }

        @Override
        public <T extends GameEntity> T chooseSingleEntityForEffect(final FCollectionView<T> optionList,
                final DelayedReveal delayedReveal, final SpellAbility sa, final String title, final boolean isOptional,
                final Player targetedPlayer, final Map<String, Object> params) {
            picks.add((isOptional ? "optional " : "required ") + optionList);
            for (final T option : optionList) {
                if (option == choose) {
                    return option;
                }
            }
            return null;
        }
    }

    private static Card current(final Card c) {
        return c.getGame().getCardState(c);
    }

    private Person person(final Game game, final Player me) {
        final Person person = new Person(game, me);
        me.dangerouslySetController(person);
        return person;
    }

    private static SpellAbility exploit(final Card stinger, final Player me) {
        final Trigger trigger = stinger.getTriggers().stream().filter(t -> t.toString().startsWith("Exploit")).findFirst()
                .orElseThrow(() -> new AssertionError("Fell Stinger has no exploit trigger"));
        final SpellAbility sa = trigger.ensureAbility().copy(stinger, me, false, true);
        sa.setActivatingPlayer(me);
        sa.setTrigger(trigger);
        return sa;
    }

    @Test
    public void exploitShowsTheCreaturesWithoutAskingFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card stinger = addCardToZone("Fell Stinger", me, ZoneType.Battlefield);
        final Card other = addCardToZone("Woolly Thoctar", me, ZoneType.Battlefield);

        person.choose = other;
        exploit(stinger, me).resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals("one choice of what to sacrifice, from 0 to 1 creatures, of both creatures: " + person.sacrifices,
                1, person.sacrifices.size());
        AssertJUnit.assertTrue(person.sacrifices.get(0), person.sacrifices.get(0).startsWith("0-1 "));
        AssertJUnit.assertTrue("the creature was not sacrificed", other.isInZone(ZoneType.Graveyard) || !other.isInPlay());
        AssertJUnit.assertTrue("Fell Stinger left play", stinger.isInPlay());
    }

    @Test
    public void exploitCanSacrificeNothing() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card stinger = addCardToZone("Fell Stinger", me, ZoneType.Battlefield);
        final Card other = addCardToZone("Woolly Thoctar", me, ZoneType.Battlefield);

        person.choose = null;
        exploit(stinger, me).resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals(1, person.sacrifices.size());
        AssertJUnit.assertTrue("something was sacrificed", stinger.isInPlay() && other.isInPlay());
    }

    @Test
    public void exploitAsksFirstWhenTheControllerDoesNotBundle() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        person.bundles = false;
        final Card stinger = addCardToZone("Fell Stinger", me, ZoneType.Battlefield);
        final Card other = addCardToZone("Woolly Thoctar", me, ZoneType.Battlefield);

        person.choose = other;
        exploit(stinger, me).resolve();
        AssertJUnit.assertEquals("the question came first: " + person.confirms, 1, person.confirms.size());
        AssertJUnit.assertEquals(1, person.sacrifices.size());
        AssertJUnit.assertFalse("the creature was not sacrificed", other.isInPlay());
    }

    @Test
    public void sacrificingThisCardStillAsks() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card stinger = addCardToZone("Fell Stinger", me, ZoneType.Battlefield);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ Sacrifice | Defined$ You | Optional$ True", stinger);
        sa.setActivatingPlayer(me);
        sa.resolve();
        AssertJUnit.assertEquals("sacrificing this has no choice to make: " + person.confirms, 1, person.confirms.size());
    }

    @Test
    public void landFromHandIsChosenWithoutAskingFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card land = addCardToZone("Mountain", me, ZoneType.Hand);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ ChangeZone | Origin$ Hand | Destination$ Battlefield"
                + " | ChangeType$ Land | ChangeNum$ 1 | Optional$ True", addCardToZone("Fell Stinger", me, ZoneType.Battlefield));
        sa.setActivatingPlayer(me);

        person.choose = null;
        sa.resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals(1, person.picks.size());
        AssertJUnit.assertTrue(person.picks.get(0), person.picks.get(0).startsWith("optional "));
        AssertJUnit.assertTrue("a land was put onto the battlefield", land.isInZone(ZoneType.Hand));

        person.choose = land;
        sa.resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertTrue("the land was not put onto the battlefield", current(land).isInPlay());
    }

    @Test
    public void triggeredExileFromHandIsNotConfirmedFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card scepter = addCardToZone("Isochron Scepter", me, ZoneType.Battlefield);
        final Card spell = addCardToZone("Searing Touch", me, ZoneType.Hand);
        final Trigger trigger = scepter.getTriggers().stream().filter(t -> t.hasParam("OptionalDecider")).findFirst()
                .orElseThrow(() -> new AssertionError("Isochron Scepter has no optional trigger"));
        final SpellAbility sa = trigger.ensureAbility().copy(scepter, me, false, true);
        sa.setActivatingPlayer(me);
        sa.setTrigger(trigger);

        person.choose = spell;
        new WrappedAbility(trigger, sa, me).resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals(1, person.picks.size());
        AssertJUnit.assertTrue(person.picks.get(0), person.picks.get(0).startsWith("optional "));
        AssertJUnit.assertTrue("the card was not exiled", current(spell).isInZone(ZoneType.Exile));
    }

    @Test
    public void isochronScepterCopiesAPersonsImprintedCard() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card scepter = addCardToZone("Isochron Scepter", me, ZoneType.Battlefield);
        final Card spell = addCardToZone("Eladamris Call", me, ZoneType.Hand);
        final Trigger trigger = scepter.getTriggers().stream().filter(t -> t.hasParam("OptionalDecider")).findFirst().get();
        final SpellAbility imprint = trigger.ensureAbility().copy(scepter, me, false, true);
        imprint.setActivatingPlayer(me);
        imprint.setTrigger(trigger);
        person.choose = spell;
        new WrappedAbility(trigger, imprint, me).resolve();
        AssertJUnit.assertTrue("exiled", current(spell).isInZone(ZoneType.Exile));
        AssertJUnit.assertEquals("imprinted", 1, current(scepter).getImprintedCards().size());
        for (int i = 0; i < 2; i++) {
            final SpellAbility play = current(scepter).getSpellAbilities().stream().filter(a -> a.isAbility()).findFirst().get();
            play.setActivatingPlayer(me);
            person.choose = current(spell);
            person.cast.clear();
            play.resolve();
            AssertJUnit.assertEquals("cast " + person.cast + " (activation " + i + ")", 1, person.cast.size());
            AssertJUnit.assertTrue("a copy was cast", person.cast.get(0).getId() != spell.getId());
            game.getStack().resolveStack();
            AssertJUnit.assertTrue("the original stays exiled, is in " + current(spell).getZone(), current(spell).isInZone(ZoneType.Exile));
            AssertJUnit.assertEquals("still imprinted", 1, current(scepter).getImprintedCards().size());
        }
    }

    @Test
    public void copyIsChosenWithoutAskingFirst() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = person(game, me);
        final Card stinger = addCardToZone("Fell Stinger", me, ZoneType.Battlefield);
        final Card other = addCardToZone("Woolly Thoctar", me, ZoneType.Battlefield);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ Clone | Choices$ Creature.Other+YouCtrl | Optional$ True", stinger);
        sa.setActivatingPlayer(me);

        person.choose = null;
        sa.resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals(1, person.picks.size());
        AssertJUnit.assertTrue(person.picks.get(0), person.picks.get(0).startsWith("optional "));
        AssertJUnit.assertEquals("Fell Stinger", stinger.getName());

        person.choose = other;
        sa.resolve();
        AssertJUnit.assertTrue("a person was asked " + person.confirms, person.confirms.isEmpty());
        AssertJUnit.assertEquals("Woolly Thoctar", stinger.getName());
    }
}
