package forge.tbld.server;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

/** New token art shows without restarting the game server (2026-12-31). */
public class TbldPicturesReloadTest {

    private static final String ONE = "# tokens\n\n[Wolf]\ntype=Token Creature - Wolf\npt=2/2\ncolor=G\n";

    private static void write(final Path file, final String text, final long time) throws Exception {
        Files.writeString(file, text);
        Files.setLastModifiedTime(file, FileTime.fromMillis(time));
    }

    @Test
    public void aChangedTokenListAndANewPictureArePickedUp() throws Exception {
        final Path dir = Files.createTempDirectory("tbld-pics");
        final Path list = dir.resolve("tokens.txt");
        write(list, ONE, 1_000_000);
        final TbldPictures.TokenFile tokens = new TbldPictures.TokenFile(list);
        AssertJUnit.assertEquals(List.of("Wolf"), tokens.names());
        write(list, ONE + "\n[Wolf2]\ntype=Token Creature - Wolf\n", 2_000_000);
        AssertJUnit.assertEquals(List.of("Wolf", "Wolf2"), tokens.names());
        // half written, then gone: the last good list stays
        write(list, ONE + "\n[Wol", 3_000_000);
        AssertJUnit.assertEquals(List.of("Wolf", "Wolf2"), tokens.names());
        Files.delete(list);
        AssertJUnit.assertEquals(List.of("Wolf", "Wolf2"), tokens.names());

        final Path picture = dir.resolve("TBLD Wolf.jpg");
        final String key = picture.toString();
        AssertJUnit.assertFalse(TbldPictures.found(key, picture, 1000));
        Files.writeString(picture, "x");
        AssertJUnit.assertFalse("not looked for again at once", TbldPictures.found(key, picture, 2000));
        AssertJUnit.assertTrue(TbldPictures.found(key, picture, 7000));
    }
}
