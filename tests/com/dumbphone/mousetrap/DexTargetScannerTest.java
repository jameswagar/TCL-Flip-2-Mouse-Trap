package com.dumbphone.mousetrap;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DexTargetScannerTest {
    public static void main(String[] args) throws Exception {
        byte[] dex = Files.readAllBytes(Paths.get(args[0]));
        String[] all = HookTargetResolver.TARGET_LITERALS;

        assertEquals("[fx.A.f, fx.E.g, fx.G.packed]", names(DexTargetScanner.scan(dex, all)),
                "only static boolean(Context,String) methods with every literal match");
        String[] two = {"com.topjohnwu.magisk", "com.android.chrome"};
        assertEquals("[fx.A.f, fx.B.f, fx.E.g, fx.G.packed]", names(DexTargetScanner.scan(dex, two)),
                "fewer required literals admit the two-literal method");
        String[] absent = {"com.topjohnwu.magisk", "no.such.literal"};
        assertEquals("[]", names(DexTargetScanner.scan(dex, absent)), "a missing literal matches nothing");
        assertEquals("[]", names(DexTargetScanner.scan(dex, new String[0])), "no literals matches nothing");

        assertThrows(new byte[] {1, 2, 3}, "tiny input must be rejected");
        byte[] badMagic = dex.clone();
        badMagic[0] = 'x';
        assertThrows(badMagic, "bad magic must be rejected");
        byte[] badEndian = dex.clone();
        badEndian[0x28] = 0;
        assertThrows(badEndian, "unsupported endianness must be rejected");

        // Hostile input: truncation and corruption may only ever produce DexFormatException
        // or a normal result, never an uncaught runtime exception.
        for (int cut = 0; cut < dex.length; cut += Math.max(1, dex.length / 400)) {
            byte[] truncated = new byte[cut];
            System.arraycopy(dex, 0, truncated, 0, cut);
            scanSafely(truncated, all);
        }
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 3000; i++) {
            byte[] mutated = dex.clone();
            for (int j = 0; j < 4; j++) mutated[0x20 + random.nextInt(mutated.length - 0x20)] = (byte) random.nextInt();
            scanSafely(mutated, all);
        }

        // Instruction walker: payload data that merely looks like const-string must be skipped.
        int[] wanted = {7, 9};
        short[] code = {
                0x001a, 7,                       // const-string v0, string@7 (real reference)
                0x000e,                          // return-void
                0x0100, 2, 0, 0,                 // packed-switch-payload: size 2, first_key
                0x001a, 9, 0, 0,                 //   targets: look like const-string @9 (data!)
                0x0200, 1, 0, 0, 0x001a, 9,      // sparse-switch-payload: size 1 (keys, targets)
                0x0300, 2, 2, 0, 0x001a, 0x0009, // fill-array-data: 2 elements x 2 bytes = 2 data units
                0x000e};
        boolean[] seen = DexTargetScanner.walk(wrap(code), 0, code.length, wanted);
        if (!seen[0] || seen[1]) {
            throw new AssertionError("only real const-string references count: " + seen[0] + "," + seen[1]);
        }
        short[] wide = {0x001b, 9, 0, 0x000e}; // const-string/jumbo string@9
        if (!DexTargetScanner.walk(wrap(wide), 0, wide.length, wanted)[1]) {
            throw new AssertionError("const-string/jumbo must be recognised");
        }
        int[][] widths = {{0x00, 1}, {0x1a, 2}, {0x1b, 3}, {0x14, 3}, {0x18, 5}, {0x6e, 3},
                {0x74, 3}, {0xfa, 4}, {0xfc, 3}, {0xb0, 1}, {0xd8, 2}, {0x2b, 3}};
        for (int[] w : widths) {
            if (DexTargetScanner.instructionWidth(w[0]) != w[1]) {
                throw new AssertionError("opcode " + w[0] + " width");
            }
        }
        short[] overrun = {0x0014, 1}; // const (3 units) cut short
        try {
            DexTargetScanner.walk(wrap(overrun), 0, overrun.length, wanted);
            throw new AssertionError("an instruction past the end must be rejected");
        } catch (DexTargetScanner.DexFormatException expected) {
            // fail closed
        }

        // Verified-by-reflection step: a match naming a missing class must fail closed.
        boolean threw = false;
        try {
            HookTargetResolver.verifyMatch(new DexTargetScanner.Match("fx.Missing", "f"),
                    DexTargetScannerTest.class.getClassLoader());
        } catch (HookTargetResolver.DiscoveryException expected) {
            threw = true;
        }
        if (!threw) throw new AssertionError("a match that cannot be loaded must fail closed");
        if (!"oc.r0".equals(DexTargetScanner.descriptorToClassName("Loc/r0;"))) {
            throw new AssertionError("descriptor conversion");
        }
        System.out.println("DexTargetScannerTest: PASS");
    }

    private static java.nio.ByteBuffer wrap(short[] units) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(units.length * 2 + 8)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (short u : units) b.putShort(u);
        b.rewind();
        return b;
    }

    private static void scanSafely(byte[] bytes, String[] literals) {
        try {
            DexTargetScanner.scan(bytes, literals);
        } catch (DexTargetScanner.DexFormatException expected) {
            // acceptable
        }
    }

    private static void assertThrows(byte[] bytes, String message) {
        try {
            DexTargetScanner.scan(bytes, HookTargetResolver.TARGET_LITERALS);
        } catch (DexTargetScanner.DexFormatException expected) {
            return;
        }
        throw new AssertionError(message);
    }

    private static String names(List<DexTargetScanner.Match> matches) {
        List<String> out = new ArrayList<String>();
        for (DexTargetScanner.Match m : matches) out.add(m.toString());
        Collections.sort(out);
        return out.toString();
    }

    private static void assertEquals(String expected, String actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }
}
