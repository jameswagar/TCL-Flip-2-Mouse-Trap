package com.dumbphone.mousetrap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Finds static boolean(Context, String) methods whose bytecode references every one of a set of
 * string literals, by reading DEX metadata only (no class loading, no code execution).
 *
 * Obfuscators rename classes and methods but cannot change string constants the code needs, so
 * the literals identify the target across launcher releases. Pure Java: host-testable.
 */
final class DexTargetScanner {
    static final class Match {
        final String className;
        final String methodName;

        Match(String className, String methodName) {
            this.className = className;
            this.methodName = methodName;
        }

        @Override public String toString() { return className + "." + methodName; }
    }

    /** Raised for any malformed or unsupported input; callers must not trust a partial result. */
    static final class DexFormatException extends RuntimeException {
        DexFormatException(String message) { super(message); }
    }

    private static final int ACC_STATIC = 0x8;
    private static final String CONTEXT = "Landroid/content/Context;";
    private static final String STRING = "Ljava/lang/String;";

    private DexTargetScanner() { }

    /** Scans every classes*.dex in the APK. Any unreadable DEX aborts the whole scan. */
    static List<Match> scanApk(String apkPath, String[] literals) throws IOException {
        List<Match> all = new ArrayList<Match>();
        ZipFile zip = new ZipFile(apkPath);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.matches("classes[0-9]*\\.dex")) continue;
                byte[] dex = readAll(zip.getInputStream(entry));
                all.addAll(scan(dex, literals));
            }
        } finally {
            try { zip.close(); } catch (IOException ignored) { }
        }
        return all;
    }

    static List<Match> scan(byte[] dex, String[] literals) {
        try {
            return scanChecked(dex, literals);
        } catch (IndexOutOfBoundsException | NegativeArraySizeException | ArithmeticException failure) {
            throw new DexFormatException("malformed DEX: " + failure.getClass().getSimpleName());
        }
    }

    private static List<Match> scanChecked(byte[] dex, String[] literals) {
        List<Match> matches = new ArrayList<Match>();
        if (dex == null || literals == null || literals.length == 0) return matches;
        if (dex.length < 0x70) throw new DexFormatException("truncated header");
        if (!(dex[0] == 'd' && dex[1] == 'e' && dex[2] == 'x' && dex[3] == '\n' && dex[7] == 0)) {
            throw new DexFormatException("bad magic");
        }
        ByteBuffer b = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt(0x28) != 0x12345678) throw new DexFormatException("unsupported endianness");
        for (String literal : literals) {
            if (indexOf(dex, ascii(literal)) < 0) return matches; // cheap reject: DEX lacks a literal
        }
        int stringCount = count(b, 0x38), stringOff = off(b, 0x3C);
        int typeCount = count(b, 0x40), typeOff = off(b, 0x44);
        int protoCount = count(b, 0x48), protoOff = off(b, 0x4C);
        int methodCount = count(b, 0x58), methodOff = off(b, 0x5C);
        int classCount = count(b, 0x60), classOff = off(b, 0x64);
        require(b, stringOff, (long) stringCount * 4);
        require(b, typeOff, (long) typeCount * 4);
        require(b, protoOff, (long) protoCount * 12);
        require(b, methodOff, (long) methodCount * 8);
        require(b, classOff, (long) classCount * 32);

        // Which string ids are the required literals?
        int[] wanted = new int[literals.length];
        for (int i = 0; i < wanted.length; i++) wanted[i] = -1;
        byte[][] literalBytes = new byte[literals.length][];
        for (int i = 0; i < literals.length; i++) literalBytes[i] = ascii(literals[i]);
        for (int s = 0; s < stringCount; s++) {
            int dataOff = b.getInt(stringOff + s * 4);
            for (int i = 0; i < literalBytes.length; i++) {
                if (wanted[i] < 0 && stringEquals(dex, dataOff, literalBytes[i])) wanted[i] = s;
            }
        }
        for (int id : wanted) if (id < 0) return matches; // literal not present as a string id

        for (int c = 0; c < classCount; c++) {
            int def = classOff + c * 32;
            int classData = b.getInt(def + 24);
            if (classData == 0) continue;
            int[] cur = new int[] {classData};
            int staticFields = uleb(dex, cur), instanceFields = uleb(dex, cur);
            int directMethods = uleb(dex, cur);
            uleb(dex, cur); // virtual_methods_size (not scanned)
            for (int i = 0; i < staticFields + instanceFields; i++) { uleb(dex, cur); uleb(dex, cur); }
            int methodIdx = 0;
            for (int i = 0; i < directMethods; i++) {
                methodIdx += uleb(dex, cur);
                int access = uleb(dex, cur);
                int codeOff = uleb(dex, cur);
                if ((access & ACC_STATIC) == 0 || codeOff == 0) continue;
                if (methodIdx < 0 || methodIdx >= methodCount) throw new DexFormatException("method index");
                int mid = methodOff + methodIdx * 8;
                int protoIdx = b.getShort(mid + 2) & 0xFFFF;
                if (!isContextStringBoolean(b, dex, protoIdx, protoCount, protoOff, typeCount,
                        typeOff, stringCount, stringOff)) continue;
                if (!referencesAll(b, codeOff, wanted)) continue;
                int classIdx = b.getShort(mid) & 0xFFFF;
                int nameIdx = b.getInt(mid + 4);
                matches.add(new Match(
                        descriptorToClassName(typeString(b, dex, classIdx, typeCount, typeOff,
                                stringCount, stringOff)),
                        stringAt(b, dex, nameIdx, stringCount, stringOff)));
            }
            // Virtual methods are never a static predicate; class_data is self-contained.
        }
        return matches;
    }

    private static boolean isContextStringBoolean(ByteBuffer b, byte[] dex, int protoIdx,
            int protoCount, int protoOff, int typeCount, int typeOff, int stringCount, int stringOff) {
        if (protoIdx >= protoCount) throw new DexFormatException("proto index");
        int p = protoOff + protoIdx * 12;
        int returnType = b.getInt(p + 4);
        int paramsOff = b.getInt(p + 8);
        if (!"Z".equals(typeString(b, dex, returnType, typeCount, typeOff, stringCount, stringOff))) {
            return false;
        }
        if (paramsOff == 0) return false;
        require(b, paramsOff, 4);
        int n = b.getInt(paramsOff);
        if (n != 2) return false;
        require(b, paramsOff + 4, 4);
        int first = b.getShort(paramsOff + 4) & 0xFFFF;
        int second = b.getShort(paramsOff + 6) & 0xFFFF;
        return CONTEXT.equals(typeString(b, dex, first, typeCount, typeOff, stringCount, stringOff))
                && STRING.equals(typeString(b, dex, second, typeCount, typeOff, stringCount, stringOff));
    }

    /** Walks the code item with correct instruction widths and collects referenced string ids. */
    private static boolean referencesAll(ByteBuffer b, int codeOff, int[] wanted) {
        require(b, codeOff, 16);
        long units = b.getInt(codeOff + 12) & 0xFFFFFFFFL;
        int insns = codeOff + 16;
        require(b, insns, units * 2);
        boolean[] seen = walk(b, insns, units, wanted);
        for (boolean s : seen) if (!s) return false;
        return true;
    }

    /** Returns, per wanted string id, whether a const-string instruction references it. */
    static boolean[] walk(ByteBuffer b, int insns, long units, int[] wanted) {
        boolean[] seen = new boolean[wanted.length];
        long i = 0;
        while (i < units) {
            int u = b.getShort(insns + (int) i * 2) & 0xFFFF;
            int op = u & 0xFF;
            long width;
            if (op == 0x00 && (u >> 8) != 0) {
                width = payloadWidth(b, insns, i, units, u >> 8);
            } else {
                width = instructionWidth(op);
                if (op == 0x1a || op == 0x1b) {
                    long idx;
                    if (op == 0x1a) {
                        if (i + 1 >= units) throw new DexFormatException("truncated const-string");
                        idx = b.getShort(insns + (int) (i + 1) * 2) & 0xFFFF;
                    } else {
                        if (i + 2 >= units) throw new DexFormatException("truncated const-string/jumbo");
                        idx = (b.getShort(insns + (int) (i + 1) * 2) & 0xFFFFL)
                                | ((b.getShort(insns + (int) (i + 2) * 2) & 0xFFFFL) << 16);
                    }
                    for (int w = 0; w < wanted.length; w++) if (idx == wanted[w]) seen[w] = true;
                }
            }
            i += width;
        }
        if (i != units) throw new DexFormatException("instruction stream overrun");
        return seen;
    }

    private static long payloadWidth(ByteBuffer b, int insns, long i, long units, int kind) {
        if (kind == 1) { // packed-switch-payload: ident, size, first_key(2), targets(size*2)
            requireUnits(i, 2, units);
            int size = b.getShort(insns + (int) (i + 1) * 2) & 0xFFFF;
            return 4L + size * 2L;
        }
        if (kind == 2) { // sparse-switch-payload: ident, size, keys(size*2), targets(size*2)
            requireUnits(i, 2, units);
            int size = b.getShort(insns + (int) (i + 1) * 2) & 0xFFFF;
            return 2L + size * 4L;
        }
        if (kind == 3) { // fill-array-data-payload: ident, width, size(2), data
            requireUnits(i, 4, units);
            int elem = b.getShort(insns + (int) (i + 1) * 2) & 0xFFFF;
            long size = (b.getShort(insns + (int) (i + 2) * 2) & 0xFFFFL)
                    | ((b.getShort(insns + (int) (i + 3) * 2) & 0xFFFFL) << 16);
            return 4L + (size * elem + 1) / 2;
        }
        throw new DexFormatException("unknown pseudo-instruction");
    }

    private static void requireUnits(long i, long need, long units) {
        if (i + need > units) throw new DexFormatException("truncated payload header");
    }

    /** Code-unit width per opcode, from the Dalvik bytecode format table. */
    static int instructionWidth(int op) {
        if (op == 0x00 || op == 0x01 || op == 0x04 || op == 0x07) return 1;
        if (op == 0x02 || op == 0x05 || op == 0x08) return 2;
        if (op == 0x03 || op == 0x06 || op == 0x09) return 3;
        if (op >= 0x0a && op <= 0x12) return 1;           // move-result..const/4
        if (op == 0x13 || op == 0x15 || op == 0x16 || op == 0x19) return 2;
        if (op == 0x14 || op == 0x17) return 3;
        if (op == 0x18) return 5;
        if (op == 0x1a || op == 0x1c) return 2;
        if (op == 0x1b) return 3;
        if (op == 0x1d || op == 0x1e) return 1;
        if (op == 0x1f || op == 0x20) return 2;
        if (op == 0x21) return 1;
        if (op == 0x22 || op == 0x23) return 2;
        if (op == 0x24 || op == 0x25 || op == 0x26) return 3;
        if (op == 0x27 || op == 0x28) return 1;
        if (op == 0x29) return 2;
        if (op == 0x2a || op == 0x2b || op == 0x2c) return 3;
        if (op >= 0x2d && op <= 0x3d) return 2;            // cmp*, if-test, if-testz
        if (op >= 0x3e && op <= 0x43) return 1;            // unused
        if (op >= 0x44 && op <= 0x6d) return 2;            // aget..sput
        if (op >= 0x6e && op <= 0x72) return 3;            // invoke-kind
        if (op == 0x73) return 1;
        if (op >= 0x74 && op <= 0x78) return 3;            // invoke-kind/range
        if (op == 0x79 || op == 0x7a) return 1;
        if (op >= 0x7b && op <= 0x8f) return 1;            // unary ops
        if (op >= 0x90 && op <= 0xaf) return 2;            // binops
        if (op >= 0xb0 && op <= 0xcf) return 1;            // binop/2addr
        if (op >= 0xd0 && op <= 0xe2) return 2;            // binop/lit16, lit8
        if (op >= 0xe3 && op <= 0xf9) return 1;            // unused
        if (op == 0xfa || op == 0xfb) return 4;            // invoke-polymorphic
        if (op == 0xfc || op == 0xfd) return 3;            // invoke-custom
        if (op == 0xfe || op == 0xff) return 2;
        throw new DexFormatException("unsupported opcode");
    }

    private static String typeString(ByteBuffer b, byte[] dex, int typeIdx, int typeCount, int typeOff,
            int stringCount, int stringOff) {
        if (typeIdx < 0 || typeIdx >= typeCount) throw new DexFormatException("type index");
        return stringAt(b, dex, b.getInt(typeOff + typeIdx * 4), stringCount, stringOff);
    }

    private static String stringAt(ByteBuffer b, byte[] dex, int stringIdx, int stringCount, int stringOff) {
        if (stringIdx < 0 || stringIdx >= stringCount) throw new DexFormatException("string index");
        int[] cur = new int[] {b.getInt(stringOff + stringIdx * 4)};
        if (cur[0] < 0 || cur[0] >= dex.length) throw new DexFormatException("string offset");
        uleb(dex, cur); // utf16 length
        int start = cur[0];
        int end = start;
        while (end < dex.length && dex[end] != 0) end++;
        if (end >= dex.length) throw new DexFormatException("unterminated string");
        // Non-ASCII names decode lossily (ISO-8859-1): they can never equal an ASCII target,
        // and a final match is re-verified by reflection before it is hooked.
        return new String(dex, start, end - start, java.nio.charset.Charset.forName("ISO-8859-1"));
    }

    private static boolean stringEquals(byte[] dex, int dataOff, byte[] literal) {
        if (dataOff < 0 || dataOff >= dex.length) throw new DexFormatException("string offset");
        int[] cur = new int[] {dataOff};
        uleb(dex, cur);
        int start = cur[0];
        if (start + literal.length >= dex.length) return false;
        for (int i = 0; i < literal.length; i++) if (dex[start + i] != literal[i]) return false;
        return dex[start + literal.length] == 0;
    }

    static String descriptorToClassName(String descriptor) {
        if (descriptor.length() < 3 || descriptor.charAt(0) != 'L'
                || descriptor.charAt(descriptor.length() - 1) != ';') {
            throw new DexFormatException("class descriptor");
        }
        return descriptor.substring(1, descriptor.length() - 1).replace('/', '.');
    }

    private static int uleb(byte[] dex, int[] cur) {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            if (cur[0] >= dex.length) throw new DexFormatException("truncated uleb128");
            int v = dex[cur[0]++] & 0xFF;
            result |= (v & 0x7F) << shift;
            if ((v & 0x80) == 0) return result;
        }
        throw new DexFormatException("uleb128 too long");
    }

    private static int count(ByteBuffer b, int at) {
        int n = b.getInt(at);
        if (n < 0 || n > 0x7FFFFF) throw new DexFormatException("table size");
        return n;
    }

    private static int off(ByteBuffer b, int at) {
        int o = b.getInt(at);
        if (o < 0) throw new DexFormatException("table offset");
        return o;
    }

    private static void require(ByteBuffer b, long offset, long length) {
        if (offset < 0 || length < 0 || offset + length > b.limit()) {
            throw new DexFormatException("out of bounds");
        }
    }

    private static byte[] ascii(String s) {
        return s.getBytes(java.nio.charset.Charset.forName("US-ASCII"));
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) if (haystack[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }
    }
}
