package io.github.vickye2.kcounter.utils;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

public final class SpriteSheetBuilder {

    public static class Slot {
        public final File file; // path to the image
        public final int row;   // row index
        public final int col;   // column index

        public Slot(File file, int row, int col) {
            this.file = file;
            this.row = row;
            this.col = col;
        }
    }

    /**
     * Combines images into a transparent sprite sheet.
     * Each input Slot determines the target row and column.
     * All images must be PNG, square, and same resolution.
     *
     * @param slots ordered list of images + their positions.
     * @param outputFile where the final PNG will be saved.
     */
    public static void build(List<Slot> slots, File outputFile) throws IOException {
        if (slots.isEmpty()) throw new IllegalArgumentException("No images given!");

        // 1. Load the first image to determine the base size
        BufferedImage ref = ImageIO.read(slots.get(0).file);
        int size = ref.getWidth();

        if (ref.getHeight() != size)
            throw new IllegalArgumentException("Image " + slots.get(0).file + " is not square!");

        // 2. Validate all images
        for (Slot s : slots) {
            BufferedImage img = ImageIO.read(s.file);
            if (img.getWidth() != size || img.getHeight() != size)
                throw new IllegalArgumentException("Image " + s.file + " has a different resolution!");
        }

        // 3. Compute the grid size needed
        int maxRow = 0;
        int maxCol = 0;
        for (Slot s : slots) {
            maxRow = Math.max(maxRow, s.row);
            maxCol = Math.max(maxCol, s.col);
        }

        int rows = maxRow + 1;
        int cols = maxCol + 1;

        // Output dimensions
        int outWidth  = cols * size;
        int outHeight = rows * size;

        // 4. Transparent canvas
        BufferedImage out = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.setColor(new Color(0,0,0,0)); // Transparent
        g.fillRect(0, 0, outWidth, outHeight);

        // Enable better rendering if needed
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // 5. Draw each image in its slot
        for (Slot s : slots) {
            BufferedImage img = ImageIO.read(s.file);

            int x = s.col * size;
            int y = s.row * size;

            g.drawImage(img, x, y, null);
        }

        g.dispose();

        ImageIO.write(out, "PNG", outputFile);
    }

    public static void main(String[] args) {
        try {
            SpriteSheetBuilder.build(
                    List.of(
                            new SpriteSheetBuilder.Slot(
                                    new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\crown.png"),
                                    0, 0),
                            new SpriteSheetBuilder.Slot(
                                    new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\star.png"),
                                    0, 1),
                            new SpriteSheetBuilder.Slot(
                                    new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\button.png"),
                                    0, 2),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\red_fox.png"),
                                    1, 0),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\creepers.png"),
                                    1, 1),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\vamps.png"),
                                    1, 2),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\yellow_creepers.png"),
                                    1, 3),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\sculk_creepers.png"),
                                    1, 4),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\snowy_fox.png"),
                                    1, 5),
                            new SpriteSheetBuilder.Slot(new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\team_logos\\hollows.png"),
                                    1, 6)
                    ),
                    new File("C:\\Users\\Java\\Downloads\\VickyEsKillCounter\\src\\main\\resources\\assets\\vickyeskillcounter\\textures\\font\\team_icons.png")
            );
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

