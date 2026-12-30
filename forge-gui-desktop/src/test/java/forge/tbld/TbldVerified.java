package forge.tbld;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Every card whose abilities an automated in-game test plays: the VERIFIED lists of the card tests.
 * {@code tbld-pool/verified.txt} must list exactly these ({@code TbldCardPoolTest} checks it).
 */
public final class TbldVerified {
    private TbldVerified() {
    }

    /** The VERIFIED list of each test that plays cards; add a new card test here. */
    static final List<List<String>> LISTS = List.of(
            TbldTestDecksTest.VERIFIED,
            TbldEradicatorTest.VERIFIED,
            TbldBlackCards1Test.VERIFIED,
            TbldBlackCards2Test.VERIFIED,
            TbldBlackCards3Test.VERIFIED,
            TbldBlackCards4Test.VERIFIED,
            TbldBlackCards5Test.VERIFIED,
            TbldMultiCards1Test.VERIFIED,
            TbldMultiCards2Test.VERIFIED,
            TbldMultiCards3Test.VERIFIED,
            TbldBlueCards1Test.VERIFIED,
            TbldBlueCards2Test.VERIFIED,
            TbldBlueCards3Test.VERIFIED,
            TbldBlueCards4Test.VERIFIED,
            TbldBlueCards5Test.VERIFIED,
            TbldGreenCards1Test.VERIFIED,
            TbldGreenCards2Test.VERIFIED,
            TbldGreenCards3Test.VERIFIED,
            TbldGreenCards4Test.VERIFIED,
            TbldRedCards1Test.VERIFIED,
            TbldRedCards2Test.VERIFIED,
            TbldRedCards3Test.VERIFIED,
            TbldRedCards4Test.VERIFIED,
            TbldWhiteCards1Test.VERIFIED,
            TbldWhiteCards2Test.VERIFIED,
            TbldWhiteCards3Test.VERIFIED,
            TbldColorlessCards1Test.VERIFIED,
            TbldColorlessCards2Test.VERIFIED,
            TbldDeckCards1Test.VERIFIED,
            TbldDeckCards2Test.VERIFIED,
            TbldDeckCards3Test.VERIFIED, TbldDeckCards4Test.VERIFIED,
            TbldDeckCards5Test.VERIFIED,
            TbldDeckCards6Test.VERIFIED,
            TbldDeckCards7Test.VERIFIED,
            TbldDeckCards8Test.VERIFIED,
            TbldDeckCards9Test.VERIFIED,
            TbldDeckCards10Test.VERIFIED, TbldDeckCards11Test.VERIFIED, TbldDeckCards12Test.VERIFIED, TbldDeckCards13Test.VERIFIED, TbldDeckCards14Test.VERIFIED,
            TbldDeckCards15Test.VERIFIED,
            TbldDeckCards16Test.VERIFIED,
            TbldDeckCards17Test.VERIFIED,
            TbldDeckCards18Test.VERIFIED,
            TbldDeckCards19Test.VERIFIED,
            TbldDeckCards20Test.VERIFIED,
            TbldDeckCards21Test.VERIFIED,
            TbldDeckCards22Test.VERIFIED, TbldDeckCards23Test.VERIFIED,
            TbldDeckCards24Test.VERIFIED, TbldDeckCards25Test.VERIFIED, TbldDeckCards26Test.VERIFIED, TbldDeckCards27Test.VERIFIED, TbldDeckCards27bTest.VERIFIED, TbldDeckCards28Test.VERIFIED,
            TbldDeckCards29Test.VERIFIED, TbldDeckCards30Test.VERIFIED, TbldDeckCards31Test.VERIFIED, TbldDeckCards32Test.VERIFIED, TbldDeckCards33Test.VERIFIED,
            TbldDeckCards34Test.VERIFIED);

    public static Set<String> all() {
        final Set<String> out = new TreeSet<>();
        LISTS.stream().flatMap(List::stream).forEach(out::add);
        return out;
    }

    /** A card listed by two tests, or null. */
    static String duplicate() {
        final Set<String> seen = new TreeSet<>();
        for (final List<String> l : LISTS) {
            for (final String n : l) {
                if (!seen.add(n)) {
                    return n;
                }
            }
        }
        return null;
    }
}
