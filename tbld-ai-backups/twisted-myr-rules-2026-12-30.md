# Removed TumbleBot rules: Twisted Myr and Buried Ruin (2026-12-30)

Brett removed these after changing Twisted Myr. Kept so they can be put back if Twisted Myr returns to how it worked before.
Line numbers are from MyrComboAi.java / MyrPilotAi.java at commit d65ab2695f3.

## 1. Choose list (Myr decklists only), MyrComboAi.pick, step 2

```java
        // 2. a mana Myr only in the graveyard: Twisted Myr brings it back
        if (!hasManaMyr && countInHandOrPlay(ai, c -> named(c, TWISTED)) == 0) {
            boolean inGraveyard = false;
            for (final Card c : ai.getCardsIn(ZoneType.Graveyard)) {
                if (isManaMyr(c)) {
                    inGraveyard = true;
                    break;
                }
            }
            if (inGraveyard) {
                final Card twisted = best(candidates, c -> named(c, TWISTED));
                if (twisted != null) {
                    return twisted;
                }
            }
        }
```
Doc line in the class comment:
```
 *         <li>no mana Myr and no Twisted Myr in hand or in play, but a mana Myr in the graveyard: Twisted Myr;</li>
```

## 2. Twisted Myr's ability (any deck), MyrPilotAi.priorityPlay step 6, and its helper

```java
        // 6. Twisted Myr returns a Myr before the mana goes anywhere else
        if (top == null && inOwnMainPhase(ai)) {
            for (final SpellAbility sa : all) {
                if (named(sa.getHostCard(), MyrComboAi.TWISTED) && sa.isActivatedAbility() && sa.getApi() == ApiType.ChangeZone) {
                    final SpellAbility twisted = twistedReturn(ai, sa, approve);
                    if (twisted != null) {
                        return twisted;
                    }
                }
            }
        }

    /** Twisted Myr's return of the best Myr it can pay for, X set to its mana value. */
    private static SpellAbility twistedReturn(final Player ai, final SpellAbility sa, final Predicate<SpellAbility> approve) {
        final List<Card> myr = new ArrayList<>();
        for (final Card c : yard(ai)) {
            if (MyrComboAi.isMyr(c) && c.isArtifact() && c.isCreature()) {
                myr.add(c);
            }
        }
        final Card preferred = MyrComboAi.pick(ai, myr, ZoneType.Battlefield);
        if (preferred != null) {
            myr.remove(preferred);
            myr.add(0, preferred);
        }
        for (final Card c : myr) {
            sa.setActivatingPlayer(ai);
            sa.setXManaCostPaid(c.getCMC());
            sa.resetTargets();
            sa.getTargets().add(c);
            if (approve.test(sa)) {
                return sa;
            }
        }
        sa.resetTargets();
        sa.setXManaCostPaid(null);
```

## 3. Twisted Myr stays home (any deck), MyrPilotAi.holdBackGalvanizers

```java
            if (named(g, "Twisted Myr")) { // stays home against any untapped creature with power 1 or more (Brett, 2026-12-17)
                boolean opposed = false;
                for (final Player opp : ai.getOpponents()) {
                    opposed |= !CardLists.filter(opp.getCreaturesInPlay(), b -> !b.isTapped() && b.getNetCombatDamage() >= 1).isEmpty();
                }
                if (opposed) {
                    combat.removeFromCombat(g);
                }
                continue;
            }
```

## 4. Buried Ruin (Myr decklists only): priorityPlay step 7, the forbids case, and its target helper

```java
        // 7. Buried Ruin only for Twisted Myr, Myr Propagator or Myr Galvanizer
        if (deck && top == null && (inOwnMainPhase(ai) || inRightOpponentsEndStep(ai))) {
            final Card wanted = buriedRuinTarget(ai);
            if (wanted != null) {
                for (final SpellAbility sa : all) {
                    if (named(sa.getHostCard(), BURIED_RUIN) && sa.getApi() == ApiType.ChangeZone) {
                        sa.resetTargets();
                        sa.getTargets().add(wanted);
                        if (approve.test(sa)) {
                            return sa;
                        }
                        sa.resetTargets();
                    }
                }
            }
        }

            case BURIED_RUIN:
                return deck && sa.getApi() == ApiType.ChangeZone; // only as priorityPlay decides

    private static Card buriedRuinTarget(final Player ai) {
        final CardCollectionView yard = yard(ai);
        for (final Card c : yard) {
            if (named(c, MyrComboAi.TWISTED)) {
                return c;
            }
        }
        for (final Card c : yard) {
            if (named(c, MyrComboAi.PROPAGATOR)) {
                return c;
            }
        }
        final boolean galvanizerOk = any(hand(ai), c -> named(c, INDUSTRY_CHARM))
                || any(hand(ai), c -> named(c, MyrComboAi.GALVANIZER)) || any(play(ai), c -> named(c, MyrComboAi.GALVANIZER));
        if (galvanizerOk) {
            for (final Card c : yard) {
                if (named(c, MyrComboAi.GALVANIZER)) {
                    return c;
                }
            }
        }
        return null;
    }
```
