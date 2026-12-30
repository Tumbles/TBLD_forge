package forge.tbld;

import com.google.common.collect.Lists;
import forge.ai.AITest;
import forge.ai.LobbyPlayerAi;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.card.mana.ManaAtom;
import forge.game.mana.Mana;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.Selection;
import forge.gamemodes.match.input.InputPayManaOfCostPayment;
import forge.gui.interfaces.IGuiGame;
import forge.player.LobbyPlayerHuman;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * While a person pays for a spell, the Auto button starts disabled when the spell is affordable only with
 * their Player Two emblem (Auto never spends it), and turns enabled once they have used the emblem and
 * what is left of the cost is payable.
 */
public class TbldAutoPayAfterEmblemTest extends AITest {

    /** A recording stand-in for the client: every {@code updateButtons} call as {label1, enable1}. */
    private final List<Object[]> buttons = Collections.synchronizedList(new ArrayList<>());

    private final List<Selection> selections = Collections.synchronizedList(new ArrayList<>());

    private IGuiGame recordingGui() {
        return (IGuiGame) Proxy.newProxyInstance(IGuiGame.class.getClassLoader(), new Class<?>[] { IGuiGame.class }, (proxy, method, args) -> {
            if ("updateButtons".equals(method.getName()) && args != null && args.length >= 6) {
                buttons.add(new Object[] { args[1], args[3] });
            }
            if ("setSelection".equals(method.getName())) {
                selections.add((Selection) args[0]);
            }
            if ("getAbilityToPlay".equals(method.getName()) && args != null && args[1] instanceof List<?> offered && !offered.isEmpty()) {
                return offered.get(0); // the client uses a single ability as it is
            }
            final Class<?> type = method.getReturnType();
            if (type == boolean.class) {
                return false;
            }
            if (type == int.class) {
                return 0;
            }
            return null;
        });
    }

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }

    private boolean lastAutoEnabled() {
        synchronized (buttons) {
            for (int i = buttons.size() - 1; i >= 0; i--) {
                if ("Auto".equals(buttons.get(i)[0])) {
                    return (Boolean) buttons.get(i)[1];
                }
            }
        }
        return false;
    }

    @Test(timeOut = 60000)
    public void autoPayEnablesOnceThePlayerTwoEmblemHasPaid() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        rules.setTbldStartingEmblems(true);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();

        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card emblem = TbldEmblems.give(game, person, 1);
        addCards("Mountain", 2, person);
        final Card ogre = addCardToZone("Rodeo Pyromancers", person, ZoneType.Hand); // {2}{R}
        final SpellAbility cast = ogre.getFirstSpellAbility();
        cast.setActivatingPlayer(person);

        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, new ManaCostBeingPaid(ogre.getManaCost()), cast, person, null, false);
        pay.showMessageInitial();
        flushEdt();
        AssertJUnit.assertFalse("Auto is enabled although it would need the emblem", lastAutoEnabled());

        pay.selectCard(emblem, null, null);
        final long deadline = System.currentTimeMillis() + 8000;
        while (!lastAutoEnabled() && System.currentTimeMillis() < deadline) {
            flushEdt();
            Thread.sleep(50);
        }
        AssertJUnit.assertTrue("the emblem was not used", person.getCardsIn(ZoneType.Command).isEmpty());
        AssertJUnit.assertTrue("Auto stayed disabled after the emblem paid its part (" + pay + "); buttons: " + describe(), lastAutoEnabled());
    }

    /** Brett, 2026-12-13: {3} with W, W, W, G and C floating must ask, not spend W, W, C by itself; only the C pays (2026-12-16). */
    @Test(timeOut = 60000)
    public void mixedFloatingManaIsNotSpentWithoutAsking() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card src = addCardToZone("Plains", person, ZoneType.Battlefield);
        for (final byte c : new byte[] { ManaAtom.WHITE, ManaAtom.WHITE, ManaAtom.WHITE, ManaAtom.GREEN, ManaAtom.COLORLESS }) {
            person.getManaPool().addMana(new Mana(c, src, null, person));
        }
        final Card spell = addCardToZone("Rodeo Pyromancers", person, ZoneType.Hand);
        final SpellAbility cast = spell.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(forge.card.mana.ManaCost.get(3));
        new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        AssertJUnit.assertEquals("the colorless mana should pay one generic, nothing else", "[{1}, {1}]", cost.getUnpaidShards().toString());
        AssertJUnit.assertEquals("colored floating mana was spent without asking", 4, person.getManaPool().totalMana());
    }


    /** Brett, 2026-12-15: with Autopay off, a generic-only cost that floating colorless mana covers is paid from it; colored mana is left. */
    @Test(timeOut = 60000)
    public void floatingColorlessPaysGenericCostEvenWithAutopayOff() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card src = addCardToZone("Plains", person, ZoneType.Battlefield);
        for (final byte c : new byte[] { ManaAtom.WHITE, ManaAtom.COLORLESS }) {
            person.getManaPool().addMana(new Mana(c, src, null, person));
        }
        final Card spell = addCardToZone("Rodeo Pyromancers", person, ZoneType.Hand);
        final SpellAbility cast = spell.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(forge.card.mana.ManaCost.get(1));
        new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        AssertJUnit.assertTrue("the colorless mana did not pay", cost.isPaid());
        AssertJUnit.assertEquals("only the colorless mana was spent", 1, person.getManaPool().getAmountOfColor((byte) ManaAtom.WHITE));
        AssertJUnit.assertEquals(1, person.getManaPool().totalMana());
    }


    /** Brett, 2026-12-15: Autopay must pay Myr Galvanizer's {1},{T} from one floating mana, tapping the Myr. */
    @Test(timeOut = 60000)
    public void autopayPaysAbilityWithTapCost() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTOPAY_FROM_POOL, "true");
        final Card myr = addCardToZone("Myr Galvanizer", person, ZoneType.Battlefield);
        myr.setSickness(false);
        for (final byte c : new byte[] { ManaAtom.GREEN, ManaAtom.GREEN, ManaAtom.BLUE, ManaAtom.BLUE }) {
            person.getManaPool().addMana(new Mana(c, myr, null, person));
        }
        final SpellAbility ab = myr.getAllSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().get();
        ab.setActivatingPlayer(person);
        final boolean played = controller.playChosenSpellAbility(ab);
        AssertJUnit.assertTrue("not played", played);
        AssertJUnit.assertTrue("Myr not tapped", myr.isTapped());
        AssertJUnit.assertEquals("exactly one mana spent", 3, person.getManaPool().totalMana());
    }
    /** Brett, 2026-12-29: the spotlight stayed on after a cost was paid: the ending prompt still said it was being paid. */
    @Test(timeOut = 60000)
    public void theSelectionStopsSayingPayingWhenThePaymentEnds() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card untapped = addCardToZone("Mountain", person, ZoneType.Battlefield);
        final Card tapped = addCardToZone("Mountain", person, ZoneType.Battlefield);
        tapped.tap(true, null, null);
        controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS, "true"); // as on the server
        AssertJUnit.assertEquals("only what can be tapped now glows white", List.of(untapped.getView()), controller.getManaSourceCards());
        final Card spell = addCardToZone("Rodeo Pyromancers", person, ZoneType.Hand);
        final SpellAbility cast = spell.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, new ManaCostBeingPaid(spell.getManaCost()), cast, person, null, false);
        pay.showMessageInitial();
        flushEdt();
        AssertJUnit.assertEquals(Selection.Spotlight.MANA, selections.get(selections.size() - 1).spotlight());
        pay.selectButtonCancel(); // paying in full ends the prompt the same way
        flushEdt();
        AssertJUnit.assertEquals(Selection.Spotlight.OFF, selections.get(selections.size() - 1).spotlight());
    }

    private String describe() {
        final StringBuilder sb = new StringBuilder();
        synchronized (buttons) {
            for (final Object[] b : buttons) {
                sb.append(b[0]).append('=').append(b[1]).append(' ');
            }
        }
        return sb.toString();
    }

    /** Brett, 2026-12-15: Copper Myr and Silver Myr give every Myr "T: Add G" and "T: Add U"; Auto is enabled for Myr Dabblers' {1}, and with Autopay on the prompt is answered by tapping the Myr. */
    @Test(timeOut = 60000)
    public void autopayTapsGrantedManaAbilitiesAndAutoIsEnabled() throws Exception {
        Thread.currentThread().setName("Game-test"); // payments run on the game thread, as on the server
        initAndCreateGame();
        final List<RegisteredPlayer> players = Lists.newArrayList(
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerHuman("person")),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("ai", null)));
        final GameRules rules = new GameRules(GameType.Constructed);
        final Game game = new Game(players, rules, new Match(rules, players, "Test"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(0));
        game.getPhaseHandler().onStackResolved();
        final Player person = game.getPlayers().get(0);
        final PlayerControllerHuman controller = (PlayerControllerHuman) person.getController();
        controller.setGui(recordingGui());
        final Card myr = addCardToZone("Copper Myr", person, ZoneType.Battlefield);
        myr.setSickness(false);
        final Card myr2 = addCardToZone("Silver Myr", person, ZoneType.Battlefield);
        myr2.setSickness(false);
        myr2.tap(true, null, null);
        game.getAction().checkStaticAbilities();
        final Card spell = addCardToZone("Myr Dabblers", person, ZoneType.Hand);
        final SpellAbility cast = spell.getFirstSpellAbility();
        cast.setActivatingPlayer(person);
        final InputPayManaOfCostPayment pay = new InputPayManaOfCostPayment(controller, new ManaCostBeingPaid(spell.getManaCost()), cast, person, null, false);
        pay.showMessageInitial();
        flushEdt();
        AssertJUnit.assertTrue("Auto is disabled although Copper Myr can pay; buttons: " + describe(), lastAutoEnabled());
        AssertJUnit.assertFalse("paid without Autopay", myr.isTapped());
        controller.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_AUTOPAY_FROM_POOL, "true");
        final ManaCostBeingPaid cost = new ManaCostBeingPaid(spell.getManaCost());
        new InputPayManaOfCostPayment(controller, cost, cast, person, null, false);
        AssertJUnit.assertTrue("Autopay did not pay the cost", cost.isPaid());
        AssertJUnit.assertTrue("Autopay did not tap Copper Myr", myr.isTapped());
    }
}
