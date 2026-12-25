package io.github.singlerr.boombox.gametest;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The city of "Night Shift": a crossing in the rain, a tunnel at both ends of the avenue and neon signs. Coordinates
 * are blocks from the crossing; the avenue runs along z and the street is the top of y = -1.
 */
final class NightShiftStage {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Height of the closed black room for the black beats. */
    static final int BLACK_ROOM = 120;

    private static final Block BLACK = Blocks.CONCRETE.black();
    private static final Block MAGENTA = Blocks.STAINED_GLASS.magenta();
    private static final Block CYAN = Blocks.STAINED_GLASS.lightBlue();
    private static final Block PURPLE = Blocks.STAINED_GLASS.purple();
    private static final Block RED = Blocks.STAINED_GLASS.red();
    private static final Block BLUE = Blocks.STAINED_GLASS.blue();
    private static final Block ORANGE = Blocks.STAINED_GLASS.orange();
    private static final Block[] NEON = {MAGENTA, CYAN, PURPLE, RED, BLUE, ORANGE};
    private static final Block[] WALLS = {Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.CONCRETE.gray(),
        Blocks.POLISHED_BLACKSTONE, Blocks.DYED_TERRACOTTA.cyan(), Blocks.DEEPSLATE_BRICKS};
    private static final Block[] LAMPS = {Blocks.OCHRE_FROGLIGHT, Blocks.SEA_LANTERN, Blocks.PEARLESCENT_FROGLIGHT,
        Blocks.SEA_LANTERN, Blocks.PEARLESCENT_FROGLIGHT};

    private final ServerLevel level;
    private final int bx;
    private final int by;
    private final int bz;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    private NightShiftStage(ServerLevel level, int bx, int by, int bz) {
        this.level = level;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
    }

    static void build(MinecraftServer server, int bx, int by, int bz) {
        NightShiftStage stage = new NightShiftStage(server.overworld(), bx, by, bz);
        stage.ground();
        stage.houses();
        stage.gate(1, 104);
        stage.gate(-1, 70);
        stage.screens();
        stage.signs();
        stage.furniture();
        stage.box(-3, BLACK_ROOM - 4, -3, 4, BLACK_ROOM + 4, 7, BLACK);
        stage.box(-2, BLACK_ROOM - 3, -2, 3, BLACK_ROOM + 3, 6, Blocks.AIR);
        for (String command : new String[] {"gamerule advance_time false", "gamerule advance_weather false",
            "gamerule spawn_mobs false", "time set " + Integer.getInteger("celerant_boombox.mvTime", 18_000), "weather rain"}) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
        }
    }

    /** Sends every loaded chunk around the players again. */
    static void resend(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ChunkPos middle = player.chunkPosition();
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    player.connection.chunkSender.markChunkPendingToSend(
                        server.overworld().getChunk(middle.x() + x, middle.z() + z));
                }
            }
        }
    }

    private void set(int x, int y, int z, Block block) {
        level.setBlock(at.set(bx + x, by + y, bz + z), block.defaultBlockState(), FLAGS);
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (int y = y0; y <= y1; y++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    private static int hash(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7FFFFFFF;
    }

    /** Glass that is lit from below or behind. */
    private void neon(int x, int y, int z, int nx, int ny, int nz, Block glass) {
        set(x, y, z, Blocks.SEA_LANTERN);
        set(x + nx, y + ny, z + nz, glass);
    }

    private void ground() {
        for (int x = -76; x <= 76; x++) {
            for (int z = -76; z <= 104; z++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                boolean plaza = ax <= 22 && az <= 22;
                boolean avenue = ax <= 8;
                boolean street = az <= 8 && ax <= 60;
                double centre = Math.hypot(x, z);
                if (Math.abs(centre - 13.0) < 0.55 || Math.abs(centre - 4.0) < 0.55) {
                    neon(x, -2, z, 0, 1, 0, centre > 9.0 ? MAGENTA : CYAN);
                } else if (plaza || avenue || street) {
                    boolean dash = !plaza && (avenue && x == 0 && Math.floorMod(z, 8) < 4
                        || street && z == 0 && Math.floorMod(x, 8) < 4);
                    boolean crossing = avenue && az >= 19 && az <= 21 && Math.floorMod(x, 2) == 0
                        || street && ax >= 19 && ax <= 21 && Math.floorMod(z, 2) == 0;
                    set(x, -1, z, dash || crossing ? Blocks.CONCRETE.white() : BLACK);
                } else if (ax == 9 || az == 9 && ax <= 60) {
                    neon(x, -2, z, 0, 1, 0, x > 0 == z > 0 ? MAGENTA : CYAN);
                } else {
                    set(x, -1, z, ax <= 12 || az <= 12 ? Blocks.POLISHED_DEEPSLATE : Blocks.CONCRETE.gray());
                }
            }
        }
    }

    private void houses() {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                // On the avenue, on the side street, and the skyline behind them.
                house(sx * 13, sz * 23, sx * 28, sz * 35, 46);
                house(sx * 13, sz * 36, sx * 28, sz * 48, 30 + hash(sx, sz, 1) % 10);
                house(sx * 23, sz * 13, sx * 36, sz * 22, 38);
                house(sx * 37, sz * 13, sx * 48, sz * 22, 22 + hash(sx, sz, 2) % 12);
                house(sx * 49, sz * 13, sx * 60, sz * 22, 30 + hash(sx, sz, 3) % 14);
                for (int x = 29; x <= 61; x += 16) {
                    for (int z = 23; z <= 55; z += 16) {
                        house(sx * x, sz * z, sx * (x + 14), sz * (z + 14), 48 + hash(sx * x, sz * z, 4) % 40);
                    }
                }
            }
        }
    }

    /** A hollow tower with lit windows, shop fronts and a line of neon over them. */
    private void house(int x0, int z0, int x1, int z1, int height) {
        int seed = hash(x0, z0, height);
        Block wall = WALLS[seed % WALLS.length];
        Block line = NEON[seed / 7 % NEON.length];
        int minX = Math.min(x0, x1);
        int maxX = Math.max(x0, x1);
        int minZ = Math.min(z0, z1);
        int maxZ = Math.max(z0, z1);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean sideX = x == minX || x == maxX;
                boolean sideZ = z == minZ || z == maxZ;
                set(x, height, z, wall);
                if (!sideX && !sideZ) {
                    continue;
                }
                set(x, height + 1, z, wall);
                int along = sideX ? z - minZ : x - minX;
                boolean pillar = along % 5 == 0 || sideX && sideZ;
                for (int y = 0; y < height; y++) {
                    int floor = y / 4;
                    boolean window = !pillar && y % 4 >= 1 && y % 4 <= 2;
                    Block block = wall;
                    if (y < 4) {
                        int shop = hash(along / 5, seed, sideX ? 5 : 6) % 5;
                        block = pillar || y == 3 ? BLACK : shop < 3 ? NEON[(seed + shop) % NEON.length] : Blocks.CONCRETE.gray();
                        if (!pillar && y < 3 && shop < 3) {
                            set(sideX ? x + (x == minX ? 1 : -1) : x, y, sideX ? z : z + (z == minZ ? 1 : -1), Blocks.SEA_LANTERN);
                        }
                    } else if (window) {
                        int lit = hash(along / 5 * 31 + floor, seed, sideX ? x : z);
                        block = lit % 5 == 0 ? LAMPS[lit / 5 % LAMPS.length] : Blocks.STAINED_GLASS.black();
                    }
                    set(x, y, z, block);
                }
            }
        }
        // The line of neon looks at the avenue and at the side street.
        for (int x = minX; x <= maxX; x++) {
            int z = Math.abs(minZ) < Math.abs(maxZ) ? minZ : maxZ;
            neon(x, 4, z, 0, 0, z > 0 ? -1 : 1, line);
        }
        for (int z = minZ; z <= maxZ; z++) {
            int x = Math.abs(minX) < Math.abs(maxX) ? minX : maxX;
            neon(x, 4, z, x > 0 ? -1 : 1, 0, 0, line);
        }
    }

    /** The big building over the avenue with a tunnel below it. */
    private void gate(int side, int end) {
        int front = side * 49;
        for (int x = -28; x <= 28; x++) {
            for (int y = 0; y <= 58; y++) {
                boolean opening = Math.abs(x) <= 8 && y <= 6;
                if (!opening) {
                    set(x, y, front, y % 6 == 0 ? Blocks.POLISHED_BLACKSTONE : BLACK);
                    set(x, y, side * 60, BLACK);
                }
            }
            box(x, 58, front, x, 58, side * 60, BLACK);
        }
        // Tunnel: tiled walls and lamps that count the metres.
        for (int z = 49; z <= end; z++) {
            for (int y = 0; y <= 7; y++) {
                boolean lamp = y == 5 && Math.floorMod(z, 6) < 3;
                Block tile = lamp ? Blocks.OCHRE_FROGLIGHT : y == 1 ? Blocks.CONCRETE.white() : Blocks.CONCRETE.lightGray();
                set(-9, y, side * z, tile);
                set(9, y, side * z, tile);
            }
            box(-8, 7, side * z, 8, 7, side * z, Blocks.CONCRETE.gray());
            if (z % 6 == 0) {
                box(-4, 6, side * z, -4, 6, side * z, Blocks.LIGHT);
                box(4, 6, side * z, 4, 6, side * z, Blocks.LIGHT);
            }
        }
        box(-9, 0, side * end, 9, 7, side * end, BLACK);
        for (int x = -9; x <= 9; x++) {
            neon(x, 7, front, 0, 0, -side, side > 0 ? MAGENTA : CYAN);
        }
        for (int y = 0; y <= 7; y++) {
            neon(-9, y, front, 0, 0, -side, side > 0 ? MAGENTA : CYAN);
            neon(9, y, front, 0, 0, -side, side > 0 ? MAGENTA : CYAN);
        }
    }

    /** Equalizers at both ends of the side street. */
    private void screens() {
        for (int side = -1; side <= 1; side += 2) {
            box(side * 61, 0, -22, side * 61, 40, 22, BLACK);
            for (int bar = -5; bar <= 5; bar++) {
                int height = 5 + (int) (15.0 * Math.abs(Math.sin(bar * 1.7 + side)) + hash(bar, side, 7) % 4);
                for (int y = 0; y < height; y++) {
                    if (y % 3 == 2) {
                        continue;
                    }
                    Block glass = y < 8 ? CYAN : y < 15 ? PURPLE : MAGENTA;
                    neon(side * 61, y + 3, bar * 3, -side, 0, 0, glass);
                    neon(side * 61, y + 3, bar * 3 + 1, -side, 0, 0, glass);
                }
            }
        }
    }

    private void signs() {
        sign("夜勤", 20, 0, 52, 49, 0, -1, MAGENTA);
        // Two by two, because the avenue is narrower than the word.
        sign("ドフ", 11, 6, 34, -49, 0, 1, CYAN);
        sign("リト", 11, -6, 34, -49, 0, 1, CYAN);
        sign("湾岸", 14, 20, 39, 23, 0, -1, CYAN);
        sign("深夜", 14, -20, 39, 23, 0, -1, RED);
        sign("拉麺", 14, 20, 39, -23, 0, 1, ORANGE);
        sign("電脳", 14, -20, 39, -23, 0, 1, PURPLE);
        sign("808", 9, 23, 35, 17, -1, 0, MAGENTA);
        sign("低音", 9, -23, 35, 17, 1, 0, CYAN);
        sign("808", 9, 23, 35, -17, -1, 0, BLUE);
        sign("重低", 9, -23, 35, -17, 1, 0, MAGENTA);
        // Blades over the pavement.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 8; i++) {
                int z = (i < 4 ? 1 : -1) * (27 + i % 4 * 6);
                Block glass = NEON[hash(side, i, 8) % NEON.length];
                int low = 7 + hash(side, i, 9) % 6;
                int high = low + 7 + hash(side, i, 10) % 7;
                for (int y = low; y <= high; y++) {
                    for (int x = 10; x <= 12; x++) {
                        boolean lit = x == 11 && (y - low) % 4 != 0;
                        set(side * x, y, z, lit ? Blocks.SEA_LANTERN : BLACK);
                        set(side * x, y, z - 1, lit ? glass : Blocks.AIR);
                        set(side * x, y, z + 1, lit ? glass : Blocks.AIR);
                    }
                }
            }
        }
    }

    /** Writes from top to bottom. {@code nx, nz} points at the reader. */
    private void sign(String text, int size, int cx, int top, int cz, int nx, int nz, Block glass) {
        int rows = text.length() * (size + 1) + 1;
        for (int row = -1; row < rows; row++) {
            for (int col = -1; col <= size; col++) {
                int side = col - size / 2;
                set(cx + nz * side, top - row, cz - nx * side, BLACK);
            }
        }
        for (int i = 0; i < text.length(); i++) {
            boolean[][] pixels = glyph(text.substring(i, i + 1), size);
            for (int row = 0; row < size; row++) {
                for (int col = 0; col < size; col++) {
                    if (pixels[row][col]) {
                        int side = col - size / 2;
                        neon(cx + nz * side, top - i * (size + 1) - row, cz - nx * side, nx, 0, nz, glass);
                    }
                }
            }
        }
    }

    private static boolean[][] glyph(String character, int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setColor(Color.WHITE);
        Font font = new Font("Yu Gothic", Font.BOLD, 100);
        Rectangle2D ink = font.createGlyphVector(graphics.getFontRenderContext(), character).getVisualBounds();
        float scale = (float) (size / Math.max(ink.getWidth(), ink.getHeight()));
        graphics.setFont(font.deriveFont(100.0F * scale));
        graphics.drawString(character, (float) (size * 0.5 - ink.getCenterX() * scale),
            (float) (size * 0.5 - ink.getCenterY() * scale));
        graphics.dispose();
        boolean[][] pixels = new boolean[size][size];
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                pixels[row][col] = image.getRaster().getSample(col, row, 0) > 105;
            }
        }
        return pixels;
    }

    private void furniture() {
        // The light of the street lamps, without lamps in the way of the camera.
        for (int x = -18; x <= 18; x += 6) {
            for (int z = -45; z <= 45; z += 6) {
                if (Math.abs(z) <= 21 || Math.abs(x) <= 6) {
                    set(x, 6, z, Blocks.LIGHT);
                }
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int z : new int[] {-46, -34, -25, 25, 34, 46}) {
                box(sx * 11, 0, z, sx * 11, 7, z, Blocks.POLISHED_BLACKSTONE_WALL);
                box(sx * 8, 8, z, sx * 11, 8, z, Blocks.POLISHED_BLACKSTONE);
                set(sx * 8, 7, z, Blocks.OCHRE_FROGLIGHT);
            }
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int i = 0; i < 3; i++) {
                    // Vending machines on the corners of the crossing.
                    int x = sx * (15 + i * 2);
                    set(x, 0, sz * 22, i == 1 ? Blocks.CONCRETE.white() : Blocks.CONCRETE.red());
                    set(x, 1, sz * 22, Blocks.PEARLESCENT_FROGLIGHT);
                    set(x, 2, sz * 22, i == 1 ? Blocks.CONCRETE.white() : Blocks.CONCRETE.red());
                }
            }
        }
    }
}
