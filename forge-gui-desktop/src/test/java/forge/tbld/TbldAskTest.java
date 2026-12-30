package forge.tbld;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.GameActionUtil;
import forge.game.ability.AbilityFactory;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.cost.CostDiscard;
import forge.game.cost.CostPart;
import forge.game.cost.CostSacrifice;
import forge.game.cost.PaymentDecision;
import forge.game.phase.PhaseType;
import forge.game.player.DelayedReveal;
import forge.game.player.Player;
import forge.game.player.PlayerController;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityView;
import forge.game.tbld.TbldAsk;
import forge.game.trigger.Trigger;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.input.InputSelectCardsFromList;
import forge.gui.interfaces.IGuiGame;
import forge.player.PlayerControllerHuman;
import forge.tbld.server.BrowserSeat;
import forge.tbld.server.CardOptions;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** How a person is asked for choices (Brett, 2026-12-30): the buttons of a selection prompt, the wording, and coins that flip without a call. */
public class TbldAskTest extends AITest {

    /** A person whose client records the buttons it is sent, and who picks the first card offered. */
    private static final class Person extends PlayerControllerHuman {
        /** The latest buttons: the main one, the second one, and whether the main one is enabled. */
        volatile String buttons;
        /** The options of the latest menu of ways to use a card. */
        final List<String> uses = new ArrayList<>();
        final List<String> offered = new ArrayList<>();
        int calls;

        Person(final Game game, final Player p) {
            super(game, p, p.getLobbyPlayer());
            setGui((IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
                if (method.getName().equals("updateButtons") && args.length == 6) {
                    buttons = args[1] + "/" + args[2] + "/" + args[3];
                }
                if (method.getName().equals("awaitInput")) {
                    ((CountDownLatch) args[0]).await();
                }
                if (method.getName().equals("getAbilityToPlay")) {
                    uses.clear();
                    ((List<?>) args[1]).forEach(view -> uses.add(((SpellAbilityView) view).getDescription()));
                }
                final Class<?> type = method.getReturnType();
                return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
            }));
            p.dangerouslySetController(this);
        }

        @Override
        public boolean separatesAbilityText() {
            return true;
        }

        @Override
        public boolean chooseBinary(final SpellAbility sa, final String question, final PlayerController.BinaryChoiceType kind,
                final Boolean defaultVal) {
            calls++;
            return true;
        }

        @Override
        public Card chooseSingleCardForZoneChange(final ZoneType destination, final List<ZoneType> origin, final SpellAbility sa,
                final CardCollection fetchList, final DelayedReveal delayedReveal, final String selectPrompt, final boolean isOptional,
                final Player decider) {
            offered.add(fetchList.toString());
            return fetchList.getFirst();
        }
    }

    private InputSelectCardsFromList select(final Person person, final int min, final int max, final boolean optional, final Card... cards) {
        final InputSelectCardsFromList input = new InputSelectCardsFromList(person, min, max, new CardCollection(List.of(cards)), null);
        input.setCancelAllowed(optional);
        if (optional) {
            input.setDeclineLabel("Decline");
        }
        input.showMessage();
        return input;
    }

    @Test
    public void anOptionalSingleChoiceHasOnlyDecline() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final InputSelectCardsFromList input = select(person, 0, 1, true, addCard("Ornithopter", me));
        AssertJUnit.assertEquals("Decline//true", person.buttons);
        AssertJUnit.assertNull("there is nothing to reset", input.resetButton());
        input.selectButtonOK();
        AssertJUnit.assertTrue("Decline chose something", input.getSelected().isEmpty());
    }

    @Test
    public void choosingUpToANumberTurnsDeclineIntoOk() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final Card thopter = addCard("Ornithopter", me);
        final InputSelectCardsFromList input = select(person, 0, 3, true, thopter, addCard("Forest", me), addCard("Mountain", me));
        AssertJUnit.assertEquals("Decline//true", person.buttons);
        AssertJUnit.assertEquals("Reset is greyed out", Boolean.FALSE, input.resetButton());
        input.selectCard(thopter, null, null);
        AssertJUnit.assertEquals("OK//true", person.buttons);
        AssertJUnit.assertEquals(Boolean.TRUE, input.resetButton());
        input.reset();
        AssertJUnit.assertTrue(input.getSelected().isEmpty());
        AssertJUnit.assertEquals("Decline//true", person.buttons);
    }

    @Test
    public void aRequiredSingleChoiceHasNoButton() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final InputSelectCardsFromList input = select(person, 1, 1, false, addCard("Forest", me), addCard("Mountain", me));
        AssertJUnit.assertEquals("//false", person.buttons);
        AssertJUnit.assertNull(input.resetButton());
    }

    @Test
    public void eachOfTwoTargetsSaysWhatItIsFor() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final SpellAbility glory = addCardToZone("Martial Glory", me, ZoneType.Hand).getFirstSpellAbility();
        glory.setActivatingPlayer(me);
        AssertJUnit.assertTrue(TbldAsk.asksForSeveralTargets(glory));
        AssertJUnit.assertEquals("to get +5/+0", TbldAsk.purpose(glory));
        AssertJUnit.assertEquals("to get +0/+5", TbldAsk.purpose(glory.getSubAbility()));
    }

    /** The cost buttons on a card in hand, as "name cost", with the option each of them uses. */
    private static Map<String, SpellAbility> chips(final Card card, final Player player) {
        final JsonObject json = new JsonObject();
        BrowserSeat.addCastCosts(json, card, player.getId());
        final Map<String, SpellAbility> chips = new LinkedHashMap<>();
        for (final JsonElement e : json.getAsJsonArray("costs")) {
            final JsonObject chip = e.getAsJsonObject();
            chips.put((chip.has("alt") ? chip.get("alt").getAsString() + " " : "") + chip.get("mana").getAsString(),
                    CardOptions.find(card, player, chip.get("key").getAsString()));
        }
        return chips;
    }

    @Test
    public void entwineIsInTheMenuAndOnTheCard() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final Card thoughts = addCardToZone("Addled Thoughts", me, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);

        final Map<String, SpellAbility> chips = chips(thoughts, me);
        AssertJUnit.assertEquals(List.of("{1}{B}", "Entwine {2}{B}{B}"), List.copyOf(chips.keySet()));
        AssertJUnit.assertTrue("the plain cost asks nothing more", chips.get("{1}{B}").areOptionalCostsDecided() && !chips.get("{1}{B}").isEntwine());
        AssertJUnit.assertTrue(chips.get("Entwine {2}{B}{B}").areOptionalCostsDecided() && chips.get("Entwine {2}{B}{B}").isEntwine());

        // Clicking the card offers entwine only when it can be paid
        addCards("Swamp", 3, me);
        final List<SpellAbility> uses = thoughts.getAllPossibleAbilities(me, false);
        AssertJUnit.assertEquals(1, person.withOptionalCosts(uses).size());
        addCard("Swamp", me);
        person.getAbilityToPlay(thoughts, person.withOptionalCosts(uses));
        AssertJUnit.assertEquals(List.of("Cast {1}{B}", "Entwine {2}{B}{B}"), person.uses);
    }

    /** Plays the choice of an additional cost on a game thread, with {@code click} given the open prompt. */
    private static SpellAbility additionalCost(final Person person, final Card card, final Consumer<InputSelectCardsFromList> click) throws Exception {
        final SpellAbility spell = card.getFirstSpellAbility();
        spell.setActivatingPlayer(person.getPlayer());
        final CompletableFuture<SpellAbility> chosen = new CompletableFuture<>();
        final Thread game = new Thread(() -> chosen.complete(person.chooseAdditionalCost(spell, GameActionUtil.getAdditionalCostSpell(spell))), "Game-cost");
        game.setDaemon(true);
        game.start();
        for (int i = 0; i < 200 && !(person.getInputQueue().getInput() instanceof InputSelectCardsFromList && person.buttons != null); i++) {
            Thread.sleep(20);
        }
        click.accept((InputSelectCardsFromList) person.getInputQueue().getInput());
        return chosen.get(5, TimeUnit.SECONDS);
    }

    @Test(timeOut = 60000)
    public void clickingACardPaysTheAdditionalCost() throws Exception {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        final Card land = addCard("Mountain", me);
        final Card mountain = addCardToZone("Mountain", me, ZoneType.Hand);

        // Radioactive Decay: the permanent clicked is sacrificed without another question
        final SpellAbility decay = additionalCost(person, addCardToZone("Radioactive Decay", me, ZoneType.Hand), input -> input.selectCard(land, null, null));
        final CostPart sacrifice = decay.getAdditionalCost().getCostParts().get(0);
        AssertJUnit.assertTrue(sacrifice instanceof CostSacrifice);
        AssertJUnit.assertEquals("//false", person.buttons.replace("/Cancel/", "//"));
        final PaymentDecision paid = sacrifice.accept(person.getCostDecisionMaker(me, decay, false, null));
        AssertJUnit.assertEquals(List.of(land), List.copyOf(paid.cards));

        // Lightning Axe: a card in hand is discarded, and paying {5} instead is a button
        person.buttons = null;
        final Card axe = addCardToZone("Lightning Axe", me, ZoneType.Hand);
        AssertJUnit.assertTrue(additionalCost(person, axe, input -> input.selectCard(mountain, null, null)).getAdditionalCost().getCostParts().get(0) instanceof CostDiscard);
        AssertJUnit.assertEquals("Pay {5}/Cancel/true", person.buttons);
        person.buttons = null;
        AssertJUnit.assertEquals(6, additionalCost(person, axe, InputSelectCardsFromList::selectButtonOK).getPayCosts().getTotalMana().getCMC());
        person.buttons = null;
        AssertJUnit.assertNull("Cancel backs out", additionalCost(person, axe, InputSelectCardsFromList::selectButtonCancel));
    }

    @Test
    public void youMayAbilitiesAskAboutTheAction() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Card bishop = addCard("Bishop of Rebirth", me);
        final Trigger trigger = bishop.getTriggers().get(0);
        final SpellAbility sa = trigger.ensureAbility().copy(bishop, me, false, true);
        sa.setActivatingPlayer(me);
        sa.setTrigger(trigger);
        sa.getTargets().add(addCardToZone("Goblin Deathraiders", me, ZoneType.Graveyard));
        final TbldAsk.Question question = TbldAsk.may(trigger.toString(), sa);
        AssertJUnit.assertEquals("Return Goblin Deathraiders to play?", question.text());
        AssertJUnit.assertEquals(List.of("Return it", "Don't return"), question.buttons());
    }

    @Test
    public void coinsFlipWithoutACallAndAreLogged() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Person person = new Person(game, me);
        final SpellAbility sa = AbilityFactory.getAbility("DB$ FlipCoin", addCard("Ornithopter", me));
        sa.setActivatingPlayer(me);
        sa.resolve();
        AssertJUnit.assertEquals("heads or tails was asked for", 0, person.calls);
        AssertJUnit.assertTrue(game.getGameLog().getLogEntries(null).stream().map(e -> e.message()).anyMatch(m ->
                m.endsWith(" flipped heads and won the flip.") || m.endsWith(" flipped tails and lost the flip.")));
    }

    @Test
    public void eachPlayerChoosesTheirOwnLandForSeedMystic() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Player opponent = game.getPlayers().get(0);
        final Person mine = new Person(game, me);
        final Person theirs = new Person(game, opponent);
        for (final Player p : game.getPlayers()) {
            addCardToZone("Ornithopter", p, ZoneType.Library);
        }
        final Card forest = addCardToZone("Forest", me, ZoneType.Hand);
        final Card mountain = addCardToZone("Mountain", opponent, ZoneType.Hand);
        final Card mystic = addCard("Seed Mystic", me);
        final SpellAbility sa = mystic.getSpellAbilities().stream().filter(s -> s.toString().contains("draws a card")).findFirst().orElseThrow();
        sa.setActivatingPlayer(me);
        AbilityUtils.resolve(sa);
        AssertJUnit.assertEquals(List.of("[" + forest + "]"), mine.offered);
        AssertJUnit.assertEquals(List.of("[" + mountain + "]"), theirs.offered);
    }
}
