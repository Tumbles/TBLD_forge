package forge.game;

import java.util.EnumSet;
import java.util.Set;

public class GameRules {
    private final GameType gameType;
    private boolean manaBurn;
    private boolean orderCombatants;
    private int poisonCountersToLose = 10; // is commonly 10, but turns into 15 for 2HG
    private int gamesPerMatch = 3;
    private int gamesToWinMatch = 2;
    private boolean playForAnte = false;
    private boolean matchAnteRarity = false;
    private boolean anteIncludeBasicLands = false;
    private boolean AISideboardingEnabled = false;
    private boolean sideboardForAI = false;
    /** TBLD: a match carried on after a restart starts a later game, so it sideboards although this is its first. */
    private boolean tbldSideboardDue = false;
    /** TBLD: what an AI swapped stays out of the game log, as a person's swaps do. */
    private boolean tbldQuietSideboarding = false;
    private final Set<GameType> appliedVariants = EnumSet.noneOf(GameType.class);
    private int simTimeout = 120;
    /** TBLD: each player starts with the emblem for their place in turn order ({@code forge.game.tbld.TbldEmblems}). */
    private boolean tbldStartingEmblems;
    /** TBLD: the first land a player plays in their first turn enters the battlefield tapped ({@code Player.playLand}). */
    private boolean tbldFirstLandEntersTapped;
    private boolean tbldCopiesIgnoreLegendRule;

    // it's a preference, not rule... but I could hardly find a better place for it
    private boolean useGrayText;

    // whether to warn about cards AI can't play well
    private boolean warnAboutAICards = true;

    public GameRules(final GameType type) {
        this.gameType = type;
    }

    public GameType getGameType() {
        return gameType;
    }

    public boolean hasManaBurn() {
        return manaBurn;
    }
    public void setManaBurn(final boolean manaBurn) {
        this.manaBurn = manaBurn;
    }

    public boolean hasOrderCombatants() {
        return orderCombatants;
    }
    public void setOrderCombatants(final boolean ordered) {
        this.orderCombatants = ordered;
    }

    public int getPoisonCountersToLose() {
        return hasAppliedVariant(GameType.TwoHeadedGiant) ? 15 : poisonCountersToLose; // 810.8d
    }
    public void setPoisonCountersToLose(final int amount) {
        this.poisonCountersToLose = amount;
    }

    public int getGamesPerMatch() {
        return gamesPerMatch;
    }
    public void setGamesPerMatch(final int gamesPerMatch) {
        this.gamesPerMatch = gamesPerMatch;
        this.gamesToWinMatch = gamesPerMatch / 2 + 1;
    }

    public boolean useAnte() {
        return playForAnte;
    }
    public void setPlayForAnte(final boolean useAnte) {
        this.playForAnte = useAnte;
    }

    public boolean getMatchAnteRarity() {
        return matchAnteRarity;
    }
    public void setMatchAnteRarity(final boolean matchRarity) {
        matchAnteRarity = matchRarity;
    }

    public boolean getAnteIncludeBasicLands() {
        return anteIncludeBasicLands;
    }
    public void setAnteIncludeBasicLands(final boolean includeBasicLands) {
        anteIncludeBasicLands = includeBasicLands;
    }

    public boolean getSideboardForAI() {
        return sideboardForAI;
    }
    public void setSideboardForAI(final boolean sideboard) {
        sideboardForAI = sideboard;
    }

    public boolean isTbldSideboardDue() {
        return tbldSideboardDue;
    }
    public void setTbldSideboardDue(final boolean due) {
        tbldSideboardDue = due;
    }
    public boolean isTbldQuietSideboarding() {
        return tbldQuietSideboarding;
    }
    public void setTbldQuietSideboarding(final boolean quiet) {
        tbldQuietSideboarding = quiet;
    }
    public boolean getAISideboardingEnabled() {
        return AISideboardingEnabled;
    }
    public void setAISideboardingEnabled(final boolean aiSideboarding) {
        AISideboardingEnabled = aiSideboarding;
    }


    public int getGamesToWinMatch() {
        return gamesToWinMatch;
    }

    public void setAppliedVariants(final Set<GameType> appliedVariants) {
        if (appliedVariants != null && !appliedVariants.isEmpty())
            this.appliedVariants.addAll(appliedVariants);
    }

    public void addAppliedVariant(final GameType variant) {
        this.appliedVariants.add(variant);
    }

    public boolean hasAppliedVariant(final GameType variant) {
        return appliedVariants.contains(variant);
    }

    public boolean hasCommander() {
        return appliedVariants.contains(GameType.Commander)
                || appliedVariants.contains(GameType.Oathbreaker)
                || appliedVariants.contains(GameType.TinyLeaders)
                || appliedVariants.contains(GameType.Brawl);
    }

    /** Teams take turns and hold priority together (CR 805), as in Two-Headed Giant. */
    public boolean hasSharedTeamTurns() {
        return appliedVariants.contains(GameType.TwoHeadedGiant);
    }

    public boolean useGrayText() {
        return useGrayText;
    }
    public void setUseGrayText(final boolean useGrayText) {
        this.useGrayText = useGrayText;
    }

    public boolean warnAboutAICards() {
        return warnAboutAICards;
    }
    public void setWarnAboutAICards(final boolean warnAboutAICards) {
        this.warnAboutAICards = warnAboutAICards;
    }

    public int getSimTimeout() {
        return this.simTimeout;
    }

    public void setSimTimeout(final int duration) {
        this.simTimeout = duration;
    }

    public boolean hasTbldStartingEmblems() {
        return tbldStartingEmblems;
    }
    public void setTbldStartingEmblems(final boolean on) {
        this.tbldStartingEmblems = on;
    }

    public boolean hasTbldFirstLandEntersTapped() {
        return tbldFirstLandEntersTapped;
    }
    public void setTbldFirstLandEntersTapped(final boolean on) {
        this.tbldFirstLandEntersTapped = on;
    }

    /** TBLD: a permanent that is a copy of another object (a Clone, a token copy) doesn't interact with the legend rule. */
    public boolean hasTbldCopiesIgnoreLegendRule() {
        return tbldCopiesIgnoreLegendRule;
    }
    public void setTbldCopiesIgnoreLegendRule(final boolean on) {
        this.tbldCopiesIgnoreLegendRule = on;
    }

    /**
     * TBLD: a game after the first of a match, rebuilt after a restart in a new Forge match: the index of the player who
     * lost the game before it (who chooses who goes first), or -1.
     */
    private int tbldPreviousLoser = -1;
    public int getTbldPreviousLoser() {
        return tbldPreviousLoser;
    }
    public void setTbldPreviousLoser(final int index) {
        this.tbldPreviousLoser = index;
    }
}
