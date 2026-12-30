/*
 * Forge: Play Magic: the Gathering.
 * Copyright (C) 2011  Forge Team
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package forge.gamemodes.match.input;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.phase.PhaseHandler;
import forge.game.player.Player;
import forge.game.player.PlayerView;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityView;
import forge.game.tbld.TbldAsk;
import forge.gamemodes.match.Selection;
import forge.localinstance.properties.ForgePreferences;
import forge.model.FModel;
import forge.player.PlayerControllerHuman;
import forge.util.ITriggerEvent;
import forge.util.Localizer;

import java.util.List;

/**
 * <p>
 * Abstract Input class.
 * </p>
 *
 * @author Forge
 * @version $Id: InputBase.java 24769 2014-02-09 13:56:04Z Hellfish $
 */
public abstract class InputBase implements java.io.Serializable, Input {
    private static final long serialVersionUID = -2531867688249685076L;

    private final PlayerControllerHuman controller;
    public InputBase(final PlayerControllerHuman controller0) {
        controller = controller0;
    }
    public final PlayerControllerHuman getController() {
        return controller;
    }
    @Override
    public PlayerView getOwner() {
        final Player owner = getController().getPlayer();
        return owner == null ? null : owner.getView();
    }

    private boolean finished = false;
    protected final boolean isFinished() { return finished; }
    protected final void setFinished() {
        finished = true;

        if (allowAwaitNextInput()) {
            controller.awaitNextInput();
        }
    }

    protected boolean allowAwaitNextInput() {
        return false;
    }

    // showMessage() is always the first method called
    @Override
    public final void showMessageInitial() {
        finished = false;
        controller.cancelAwaitNextInput();
        if (isBusy()) {
            return;
        }
        showMessage();
        // showMessage can finish the input, which has already reset the selection
        if (!isFinished()) {
            showSelection();
        }
    }

    protected abstract void showMessage();

    /** Whether an action this input started is still running. That action shows the input again when it ends. */
    protected boolean isBusy() {
        return false;
    }

    /**
     * TBLD (Brett, 2026-12-29): whether the client shows a Reset button beside the main one, which takes back everything chosen so far:
     * null for none, false for a greyed-out one (nothing is chosen yet).
     */
    public Boolean resetButton() {
        return null;
    }

    /** TBLD: the Reset button was pressed. */
    public void reset() {
    }

    /** What this prompt marks. */
    protected Selection getSelection() {
        return Selection.NONE;
    }

    /** The cards this prompt highlights as worth acting on. */
    protected List<CardView> getActionable() {
        return List.of();
    }

    /** The permanents and emblems to mark as usable for mana, where that isn't already marked by {@link #getActionable}. */
    protected List<CardView> getManaSources() {
        return List.of();
    }

    /** Why the client dims the rest of the board while this prompt is up. */
    protected Selection.Spotlight spotlight() {
        return Selection.Spotlight.OFF;
    }

    /** Sends this prompt's marks, with the targets kept marked while a spell's cost is paid. */
    protected final void showSelection() {
        controller.getGui().setSelection(getSelection().withChosen(controller.getKeptMarks()).withActionable(getActionable())
                .withSpotlight(isFinished() ? Selection.Spotlight.OFF : spotlight())
                .withManaSources(isFinished() ? List.of() : getManaSources()));
    }

    @Override
    public final void selectPlayer(final Player player, final ITriggerEvent triggerEvent) {
        if (isFinished()) { return; }
        onPlayerSelected(player, triggerEvent);
    }

    @Override
    public boolean selectAbility(final SpellAbility ab) {
        return false;
    }

    @Override
    public final void selectButtonCancel() {
        if (isFinished()) { return; }
        onCancel();
    }

    @Override
    public final void selectButtonOK() {
        if (isFinished()) { return; }
        onOk();
    }

    @Override
    public final boolean selectCard(final Card c, final List<Card> otherCardsToSelect, final ITriggerEvent triggerEvent) {
        if (isFinished()) { return false; }
        return onCardSelected(c, otherCardsToSelect, triggerEvent);
    }

    protected boolean onCardSelected(final Card c, final List<Card> otherCardsToSelect, final ITriggerEvent triggerEvent) {
        return false;
    }
    protected void onPlayerSelected(final Player player, final ITriggerEvent triggerEvent) {}
    protected void onCancel() {}
    protected void onOk() {}

    protected final void showMessage(final String message) {
        showMessage(message, (CardView) null);
    }
    protected final void showMessage(final String message, final SpellAbilityView sav) {
        showMessage(message, sav.getHostCard());
    }
    protected final void showMessage(final String message, final CardView card) {
        showMessage(message, card, null);
    }
    /** {@code about}: what the spell or ability the prompt is for says, for a client that shows it apart from the instruction. */
    protected final void showMessage(final String message, final CardView card, final String about) {
        controller.setPromptAbout(about);
        controller.getGui().showPromptMessage(getOwner(), message, card);
    }

    /**
     * TBLD: what a spell or ability says, for a client that shows it apart from the prompt's instruction (Brett, 2026-11-28);
     * null for any other client, whose prompt has it in the message, or when there is nothing to say.
     */
    protected final String aboutText(final SpellAbility sa) {
        if (sa == null || !controller.separatesAbilityText() || TbldAsk.isOwnDoing(sa, controller.getPlayer())) {
            return null;
        }
        String text = sa.toString();
        if (text.isEmpty() && sa.getRootAbility() != null) {
            text = sa.getRootAbility().toString();
        }
        if (sa.getHostCard() != null) {
            text = text.replace("CARDNAME", sa.getHostCard().getTranslatedName());
        }
        text = text.replace("(Targeting ERROR)", "").trim();
        return text.isEmpty() ? null : text;
    }

    protected String getTurnPhasePriorityMessage(final Game game) {
        final PhaseHandler ph = game.getPhaseHandler();
        final StringBuilder sb = new StringBuilder();
        Localizer localizer = Localizer.getInstance();
        sb.append(localizer.getMessage("lblPriority")).append(": ").append(ph.getPriorityPlayer()).append("\n");
        sb.append(localizer.getMessage("lblTurn")).append(": ").append(ph.getTurn()).append(" (").append(ph.getPlayerTurn()).append(")");

        if (!game.isNeitherDayNorNight()) {
            sb.append("  [");

            String dayLabel = game.isDay() ? "Day" : "Night";

            sb.append(Localizer.getInstance().getMessage("lbl" + dayLabel));
            sb.append("]");
        }

        sb.append("\n");
        sb.append(localizer.getMessage("lblPhase")).append(": ").append(ph.getPhase().nameForUi).append("\n");
        sb.append(localizer.getMessage("lblStack")).append(": ");
        if (!game.getStack().isEmpty()) {
            sb.append(game.getStack().size()).append(" ").append(localizer.getMessage("lbltoResolve"));
        } else {
            sb.append(localizer.getMessage("lblEmpty"));
        }
        if (FModel.getPreferences().getPrefBoolean(ForgePreferences.FPref.UI_SHOW_STORM_COUNT_IN_PROMPT)) {
            int stormCount = game.getView().getStormCount();
            if (stormCount > 0) {
                sb.append("\n").append(localizer.getMessage("lblStormCount")).append(": ").append(stormCount);
            }
        }

        if (controller.macros() != null) {
            boolean isRecording = controller.macros().isRecording();
            String pbText = controller.macros().playbackText();
            if (pbText != null) {
                sb.append("\n");
                if (isRecording) {
                    sb.append("Macro Recording -- ");
                } else {
                    sb.append("Macro Playback -- ");
                }

                sb.append(pbText);
            } else if (isRecording) {
                sb.append("\n").append("Macro Recording -- ");
            }
        }

        return sb.toString();
    }
}
