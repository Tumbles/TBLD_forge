import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Reads a card's rarity from its set symbol (the gear right of the type line): black Common, silver Uncommon, gold Rare.
 * Usage: java GearRarity.java picture...   Prints "path<TAB>Common|Uncommon|Rare" (or "unknown") per picture.
 * Measured on the 2,600 pool pictures: the gear's ring is dark for Common, strongly yellow for Rare, grey for Uncommon.
 */
public class GearRarity {
  public static void main(String[] a) throws Exception {
    for (String f : a) {
      String r = "unknown";
      try { r = rarity(ImageIO.read(new File(f))); } catch (Exception e) { }
      System.out.println(f + "\t" + r);
    }
  }
  static String rarity(BufferedImage im) {
    int W = im.getWidth(), H = im.getHeight();
    if (Math.abs((double) H / W - 523.0 / 375) > 0.03) return "unknown"; // not a standard portrait card
    double sc = W / 375.0, cx = 335 * sc - 1.8 * sc, cy = H * 308.0 / 523 - 2.2 * sc;
    double n = 0, dark = 0, chroma = 0, mid = 0;
    for (int y = (int) (cy - 8 * sc); y <= cy + 8 * sc; y++) for (int x = (int) (cx - 8 * sc); x <= cx + 8 * sc; x++) {
      double d = Math.hypot(x - cx, y - cy) / sc;
      if (d < 4.2 || d > 6.6) continue;
      int p = im.getRGB(x, y), r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
      double L = 0.3 * r + 0.59 * g + 0.11 * b;
      n++;
      if (L < 85) dark++;
      else if (L < 225) { chroma += Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)); mid++; }
    }
    if (n == 0) return "unknown";
    double dk = dark / n, ch = mid > 0 ? chroma / mid : 0;
    if (ch > 35) return "Rare";
    if (dk > 0.35) return "Common";
    return "Uncommon";
  }
}
