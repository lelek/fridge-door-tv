package net.gebarowski.fridgedoor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * QR code (ISO/IEC 18004) for a short text: byte mode, error correction level M,
 * versions 1 to 15, fixed mask 0. Any mask is valid; the penalty-based choice only
 * improves scanning margins, which a large TV picture does not need.
 */
public final class QrCode {
    private static final int MAX_VERSION = 15;
    private static final int[] ECC_CODEWORDS_PER_BLOCK = {0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24};
    private static final int[] ECC_BLOCKS = {0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10};
    private static final int FORMAT_BITS_LEVEL_M = 0;
    private static final int MASK = 0;

    public final int size;
    private final int version;
    private final boolean[][] dark;
    private final boolean[][] reserved;

    private QrCode(int version) {
        this.version = version;
        this.size = version * 4 + 17;
        this.dark = new boolean[size][size];
        this.reserved = new boolean[size][size];
    }

    public static QrCode encode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        QrCode qr = new QrCode(smallestVersionFor(bytes.length));
        qr.drawFunctionPatterns();
        qr.drawCodewords(qr.withErrorCorrection(qr.dataCodewords(bytes)));
        qr.applyMask();
        qr.drawFormatBits();
        return qr;
    }

    public boolean isDark(int x, int y) {
        return dark[y][x];
    }

    private static int smallestVersionFor(int byteCount) {
        for (int v = 1; v <= MAX_VERSION; v++) {
            int bitsNeeded = 4 + countBits(v) + byteCount * 8;
            if (bitsNeeded <= dataCodewordCount(v) * 8) return v;
        }
        throw new IllegalArgumentException("Text too long for a QR code: " + byteCount + " bytes");
    }

    private static int countBits(int version) {
        return version < 10 ? 8 : 16;
    }

    private static int rawModuleCount(int version) {
        int modules = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int alignmentCount = version / 7 + 2;
            modules -= (25 * alignmentCount - 10) * alignmentCount - 55;
            if (version >= 7) modules -= 36;
        }
        return modules;
    }

    private static int dataCodewordCount(int version) {
        return rawModuleCount(version) / 8 - ECC_CODEWORDS_PER_BLOCK[version] * ECC_BLOCKS[version];
    }

    private byte[] dataCodewords(byte[] text) {
        BitBuffer bits = new BitBuffer(dataCodewordCount(version) * 8);
        bits.append(0b0100, 4);
        bits.append(text.length, countBits(version));
        for (byte b : text) bits.append(b & 0xFF, 8);
        bits.append(0, Math.min(4, bits.capacity - bits.length));
        bits.append(0, (8 - bits.length % 8) % 8);
        for (int pad = 0xEC; bits.length < bits.capacity; pad ^= 0xEC ^ 0x11) bits.append(pad, 8);
        return bits.bytes;
    }

    private byte[] withErrorCorrection(byte[] data) {
        int blockCount = ECC_BLOCKS[version];
        int eccLength = ECC_CODEWORDS_PER_BLOCK[version];
        int rawCodewords = rawModuleCount(version) / 8;
        int shortBlockCount = blockCount - rawCodewords % blockCount;
        int shortBlockLength = rawCodewords / blockCount;
        byte[] divisor = ReedSolomon.divisor(eccLength);

        byte[][] blocks = new byte[blockCount][];
        for (int i = 0, k = 0; i < blockCount; i++) {
            int dataLength = shortBlockLength - eccLength + (i < shortBlockCount ? 0 : 1);
            byte[] blockData = Arrays.copyOfRange(data, k, k + dataLength);
            k += dataLength;
            byte[] block = Arrays.copyOf(blockData, shortBlockLength + 1);
            byte[] ecc = ReedSolomon.remainder(blockData, divisor);
            System.arraycopy(ecc, 0, block, block.length - eccLength, eccLength);
            blocks[i] = block;
        }

        byte[] interleaved = new byte[rawCodewords];
        int k = 0;
        for (int i = 0; i < shortBlockLength + 1; i++) {
            for (int j = 0; j < blockCount; j++) {
                boolean shortBlockGap = i == shortBlockLength - eccLength && j < shortBlockCount;
                if (!shortBlockGap) interleaved[k++] = blocks[j][i];
            }
        }
        return interleaved;
    }

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {
            setReserved(6, i, i % 2 == 0);
            setReserved(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int[] positions = alignmentPositions();
        int last = positions.length - 1;
        for (int i = 0; i <= last; i++) {
            for (int j = 0; j <= last; j++) {
                boolean overlapsFinder = (i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0);
                if (!overlapsFinder) drawAlignment(positions[i], positions[j]);
            }
        }
        drawFormatBits();
        drawVersion();
    }

    private void drawFinder(int centerX, int centerY) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = centerX + dx;
                int y = centerY + dy;
                int ring = Math.max(Math.abs(dx), Math.abs(dy));
                if (x >= 0 && x < size && y >= 0 && y < size) setReserved(x, y, ring != 2 && ring != 4);
            }
        }
    }

    private void drawAlignment(int centerX, int centerY) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setReserved(centerX + dx, centerY + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private int[] alignmentPositions() {
        if (version == 1) return new int[0];
        int count = version / 7 + 2;
        int step = (version * 8 + count * 3 + 5) / (count * 4 - 4) * 2;
        int[] positions = new int[count];
        positions[0] = 6;
        for (int i = count - 1, position = size - 7; i >= 1; i--, position -= step) positions[i] = position;
        return positions;
    }

    private void drawFormatBits() {
        int data = FORMAT_BITS_LEVEL_M << 3 | MASK;
        int remainder = data;
        for (int i = 0; i < 10; i++) remainder = (remainder << 1) ^ ((remainder >>> 9) * 0x537);
        int bits = (data << 10 | remainder) ^ 0x5412;

        for (int i = 0; i <= 5; i++) setReserved(8, i, bit(bits, i));
        setReserved(8, 7, bit(bits, 6));
        setReserved(8, 8, bit(bits, 7));
        setReserved(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) setReserved(14 - i, 8, bit(bits, i));

        for (int i = 0; i < 8; i++) setReserved(size - 1 - i, 8, bit(bits, i));
        for (int i = 8; i < 15; i++) setReserved(8, size - 15 + i, bit(bits, i));
        setReserved(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7) return;
        int remainder = version;
        for (int i = 0; i < 12; i++) remainder = (remainder << 1) ^ ((remainder >>> 11) * 0x1F25);
        int bits = version << 12 | remainder;
        for (int i = 0; i < 18; i++) {
            int a = size - 11 + i % 3;
            int b = i / 3;
            setReserved(a, b, bit(bits, i));
            setReserved(b, a, bit(bits, i));
        }
    }

    private void drawCodewords(byte[] codewords) {
        int bitIndex = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            boolean upward = ((right + 1) & 2) == 0;
            for (int vertical = 0; vertical < size; vertical++) {
                int y = upward ? size - 1 - vertical : vertical;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (!reserved[y][x] && bitIndex < codewords.length * 8) {
                        dark[y][x] = bit(codewords[bitIndex >>> 3], 7 - (bitIndex & 7));
                        bitIndex++;
                    }
                }
            }
        }
    }

    private void applyMask() {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!reserved[y][x] && (x + y) % 2 == 0) dark[y][x] = !dark[y][x];
            }
        }
    }

    private void setReserved(int x, int y, boolean isDark) {
        dark[y][x] = isDark;
        reserved[y][x] = true;
    }

    private static boolean bit(int value, int index) {
        return ((value >>> index) & 1) != 0;
    }

    private static final class BitBuffer {
        final int capacity;
        final byte[] bytes;
        int length;

        BitBuffer(int capacity) {
            this.capacity = capacity;
            this.bytes = new byte[capacity / 8];
        }

        void append(int value, int bitCount) {
            for (int i = bitCount - 1; i >= 0; i--, length++) {
                if (bit(value, i)) bytes[length >>> 3] |= (byte) (0x80 >>> (length & 7));
            }
        }
    }

    private static final class ReedSolomon {
        private ReedSolomon() {}

        static byte[] divisor(int degree) {
            byte[] result = new byte[degree];
            result[degree - 1] = 1;
            int root = 1;
            for (int i = 0; i < degree; i++) {
                for (int j = 0; j < degree; j++) {
                    result[j] = (byte) multiply(result[j] & 0xFF, root);
                    if (j + 1 < degree) result[j] ^= result[j + 1];
                }
                root = multiply(root, 0x02);
            }
            return result;
        }

        static byte[] remainder(byte[] data, byte[] divisor) {
            byte[] result = new byte[divisor.length];
            for (byte b : data) {
                int factor = (b ^ result[0]) & 0xFF;
                System.arraycopy(result, 1, result, 0, result.length - 1);
                result[result.length - 1] = 0;
                for (int i = 0; i < result.length; i++) result[i] ^= (byte) multiply(divisor[i] & 0xFF, factor);
            }
            return result;
        }

        /** Multiplication in GF(2^8) modulo the QR polynomial x^8 + x^4 + x^3 + x^2 + 1. */
        private static int multiply(int x, int y) {
            int product = 0;
            for (int i = 7; i >= 0; i--) {
                product = (product << 1) ^ ((product >>> 7) * 0x11D);
                product ^= ((y >>> i) & 1) * x;
            }
            return product;
        }
    }
}
