package forge.gamemodes.match;

import forge.game.card.CardView;
import forge.game.spellability.StackItemView;
import forge.trackable.TrackableObject;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * What the waiting prompt marks: the cards (with how many to pick), players and stack items it accepts, what is already
 * chosen, and the cards worth acting on. A card listed twice in {@code actionable} is marked more strongly. {@code spotlight}
 * is why the client dims the rest of the board (paying a cost, declaring attackers or blockers); it is part of the selection so
 * that it ends with the prompt that set it.
 */
public record Selection(List<CardView> cards, int min, int max, List<TrackableObject> targets,
                        List<TrackableObject> chosen, List<CardView> actionable, Spotlight spotlight,
                        List<CardView> manaSources) implements Serializable {
    public enum Spotlight { OFF, MANA, CARDS, COMBAT }

    public Selection(final List<CardView> cards, final int min, final int max, final List<TrackableObject> targets,
                     final List<TrackableObject> chosen, final List<CardView> actionable) {
        this(cards, min, max, targets, chosen, actionable, Spotlight.OFF, List.of());
    }

    @Serial
    private static final long serialVersionUID = 1L;

    public static final Selection NONE = new Selection(List.of(), 0, 0, List.of(), List.of(), List.of());

    public static Selection ofChosen(final List<? extends TrackableObject> chosen) {
        return new Selection(List.of(), 0, 0, List.of(), new ArrayList<>(chosen), List.of());
    }

    public Selection withChosen(final List<? extends TrackableObject> more) {
        if (more.isEmpty()) {
            return this;
        }
        final List<TrackableObject> all = new ArrayList<>(chosen);
        all.addAll(more);
        return new Selection(cards, min, max, targets, all, actionable, spotlight, manaSources);
    }

    public Selection withActionable(final List<CardView> actionable) {
        return new Selection(cards, min, max, targets, chosen, actionable, spotlight, manaSources);
    }

    public Selection withSpotlight(final Spotlight spotlight) {
        return new Selection(cards, min, max, targets, chosen, actionable, spotlight, manaSources);
    }

    /** The permanents and emblems whose mana abilities the prompt lets the player activate. */
    public Selection withManaSources(final List<CardView> manaSources) {
        return new Selection(cards, min, max, targets, chosen, actionable, spotlight, manaSources);
    }

    public boolean offersStackItems() {
        return targets.stream().anyMatch(StackItemView.class::isInstance);
    }
}
