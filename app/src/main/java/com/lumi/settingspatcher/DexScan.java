package com.lumi.settingspatcher;

import android.content.pm.ApplicationInfo;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/* Minimal dex reader used to find obfuscated classes by SHAPE instead of by name. */
final class DexScan {
    private DexScan() {}

    /** Receives a method's return type and parameter types as dex descriptors. */
    interface ProtoMatcher {
        boolean matches(String returnType, List<String> params);
    }

    // ── public API ───────────────────────────────────────────────────────────────────────
    static List<String> classesReferencing(ApplicationInfo ai, String needle) {
        return classesReferencing(apksOf(ai), needle);
    }

    static List<String> classesWithMethod(ApplicationInfo ai, String methodName, ProtoMatcher m) {
        return classesWithMethod(apksOf(ai), methodName, m);
    }

    static List<String> apksOf(ApplicationInfo ai) {
        List<String> apks = new ArrayList<>();
        if (ai.sourceDir != null) apks.add(ai.sourceDir);
        if (ai.splitSourceDirs != null) for (String s : ai.splitSourceDirs) apks.add(s);
        return apks;
    }

    // ── same, for explicit APK paths (also used by the offline test) ─────────────────────
    static List<String> classesReferencing(List<String> apks, final String needle) {
        final Set<String> out = new LinkedHashSet<>();
        forEachDex(apks, new DexVisitor() {
            @Override public void visit(ByteBuffer b) { scanStringRefs(b, needle, out); }
        });
        return new ArrayList<>(out);
    }

    static List<String> classesWithMethod(List<String> apks, final String methodName, final ProtoMatcher m) {
        final Set<String> out = new LinkedHashSet<>();
        forEachDex(apks, new DexVisitor() {
            @Override public void visit(ByteBuffer b) { scanMethods(b, methodName, m, out); }
        });
        return new ArrayList<>(out);
    }

    /** Does any dex reference the method {@code className.methodName} (class given as "com.x.Y")? */
    static boolean hasMethodRef(List<String> apks, String className, String methodName) {
        final boolean[] found = {false};
        final String desc = "L" + className.replace('.', '/') + ";";
        final String name = methodName;
        forEachDex(apks, new DexVisitor() {
            @Override public void visit(ByteBuffer b) {
                if (!found[0] && scanMethodRef(b, desc, name)) found[0] = true;
            }
        });
        return found[0];
    }

    /** Classes that declare a String field called {@code fieldName}; with {@code enumOnly}, only enums. */
    static List<String> classesWithStringField(List<String> apks, final String fieldName, final boolean enumOnly) {
        final Set<String> out = new LinkedHashSet<>();
        forEachDex(apks, new DexVisitor() {
            @Override public void visit(ByteBuffer b) { scanStringFields(b, fieldName, enumOnly, out); }
        });
        return new ArrayList<>(out);
    }

    // ── plumbing ─────────────────────────────────────────────────────────────────────────
    private interface DexVisitor { void visit(ByteBuffer dex); }

    private static void forEachDex(List<String> apks, DexVisitor v) {
        for (String apk : apks) {
            try (ZipFile zf = new ZipFile(apk)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    if (!n.startsWith("classes") || !n.endsWith(".dex") || n.contains("/")) continue;
                    try (InputStream in = zf.getInputStream(e)) {
                        v.visit(ByteBuffer.wrap(readAll(in, (int) e.getSize())).order(ByteOrder.LITTLE_ENDIAN));
                    } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) { }
        }
    }

    private static byte[] readAll(InputStream in, int sizeHint) throws java.io.IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(Math.max(sizeHint, 1 << 16));
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    // ── const-string references ──────────────────────────────────────────────────────────
    private static void scanStringRefs(ByteBuffer b, String needle, Set<String> out) {
        int stringIdsSize = b.getInt(0x38), stringIdsOff = b.getInt(0x3c);
        int typeIdsOff = b.getInt(0x44);
        int classDefsSize = b.getInt(0x60), classDefsOff = b.getInt(0x64);

        byte[] want = needle.getBytes(StandardCharsets.UTF_8);
        int wantIdx = -1;
        for (int i = 0; i < stringIdsSize; i++) {
            if (stringEquals(b, b.getInt(stringIdsOff + i * 4), want)) { wantIdx = i; break; }
        }
        if (wantIdx < 0) return;

        for (int c = 0; c < classDefsSize; c++) {
            int def = classDefsOff + c * 32;
            int classDataOff = b.getInt(def + 24);
            if (classDataOff == 0) continue;
            int[] pos = {classDataOff};
            int staticFields = uleb(b, pos), instanceFields = uleb(b, pos);
            int direct = uleb(b, pos), virtual = uleb(b, pos);
            for (int i = 0; i < staticFields + instanceFields; i++) { uleb(b, pos); uleb(b, pos); }
            boolean hit = false;
            for (int pass = 0; pass < 2 && !hit; pass++) {
                int count = pass == 0 ? direct : virtual;
                for (int m = 0; m < count && !hit; m++) {
                    uleb(b, pos);                 // method_idx_diff
                    uleb(b, pos);                 // access flags
                    int codeOff = uleb(b, pos);
                    if (codeOff != 0 && refs(b, codeOff, wantIdx)) hit = true;
                }
            }
            if (hit) addClass(b, def, stringIdsOff, typeIdsOff, out);
        }
    }

    /** const-string (0x1a, 21c) or const-string/jumbo (0x1b, 31c) of string index {@code idx} in this code item? */
    private static boolean refs(ByteBuffer b, int codeOff, int idx) {
        int insnsSize = b.getInt(codeOff + 12);
        int start = codeOff + 16;
        int end = start + insnsSize * 2;
        for (int p = start; p + 3 < end; p += 2) {
            int op = b.get(p) & 0xff;
            if (op == 0x1a) {
                if ((b.getShort(p + 2) & 0xffff) == idx) return true;
            } else if (op == 0x1b && p + 5 < end) {
                if (b.getInt(p + 2) == idx) return true;
            }
        }
        return false;
    }

    // ── method prototypes ────────────────────────────────────────────────────────────────
    private static void scanMethods(ByteBuffer b, String methodName, ProtoMatcher matcher, Set<String> out) {
        int stringIdsOff = b.getInt(0x3c);
        int typeIdsOff = b.getInt(0x44);
        int protoIdsOff = b.getInt(0x4c);
        int methodIdsOff = b.getInt(0x5c);
        int classDefsSize = b.getInt(0x60), classDefsOff = b.getInt(0x64);

        for (int c = 0; c < classDefsSize; c++) {
            int def = classDefsOff + c * 32;
            int classDataOff = b.getInt(def + 24);
            if (classDataOff == 0) continue;
            int[] pos = {classDataOff};
            int staticFields = uleb(b, pos), instanceFields = uleb(b, pos);
            int direct = uleb(b, pos), virtual = uleb(b, pos);
            for (int i = 0; i < staticFields + instanceFields; i++) { uleb(b, pos); uleb(b, pos); }
            boolean hit = false;
            for (int pass = 0; pass < 2; pass++) {
                int count = pass == 0 ? direct : virtual;
                int methodIdx = 0;
                for (int m = 0; m < count; m++) {
                    methodIdx += uleb(b, pos);    // method_idx_diff (accumulates within one list)
                    uleb(b, pos);                 // access flags
                    uleb(b, pos);                 // code_off
                    if (hit) continue;
                    int mid = methodIdsOff + methodIdx * 8;
                    int protoIdx = b.getShort(mid + 2) & 0xffff;
                    int nameIdx = b.getInt(mid + 4);
                    if (methodName != null
                            && !readString(b, b.getInt(stringIdsOff + nameIdx * 4)).equals(methodName)) continue;
                    int proto = protoIdsOff + protoIdx * 12;
                    String ret = typeDescriptor(b, stringIdsOff, typeIdsOff, b.getInt(proto + 4));
                    List<String> params = new ArrayList<>();
                    int paramsOff = b.getInt(proto + 8);
                    if (paramsOff != 0) {
                        int n = b.getInt(paramsOff);
                        for (int k = 0; k < n; k++) {
                            params.add(typeDescriptor(b, stringIdsOff, typeIdsOff,
                                    b.getShort(paramsOff + 4 + k * 2) & 0xffff));
                        }
                    }
                    if (matcher.matches(ret, params)) hit = true;
                }
            }
            if (hit) addClass(b, def, stringIdsOff, typeIdsOff, out);
        }
    }

    // ── method references ────────────────────────────────────────────────────────────────
    private static boolean scanMethodRef(ByteBuffer b, String classDesc, String methodName) {
        int stringIdsSize = b.getInt(0x38), stringIdsOff = b.getInt(0x3c);
        int typeIdsSize = b.getInt(0x40), typeIdsOff = b.getInt(0x44);
        int methodIdsSize = b.getInt(0x58), methodIdsOff = b.getInt(0x5c);

        int clsStr = -1, nameStr = -1;
        byte[] wantCls = classDesc.getBytes(StandardCharsets.UTF_8);
        byte[] wantName = methodName.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < stringIdsSize && (clsStr < 0 || nameStr < 0); i++) {
            int off = b.getInt(stringIdsOff + i * 4);
            if (clsStr < 0 && stringEquals(b, off, wantCls)) clsStr = i;
            else if (nameStr < 0 && stringEquals(b, off, wantName)) nameStr = i;
        }
        if (clsStr < 0 || nameStr < 0) return false;
        int clsType = -1;
        for (int i = 0; i < typeIdsSize; i++) {
            if (b.getInt(typeIdsOff + i * 4) == clsStr) { clsType = i; break; }
        }
        if (clsType < 0) return false;
        for (int i = 0; i < methodIdsSize; i++) {
            int mid = methodIdsOff + i * 8;
            if ((b.getShort(mid) & 0xffff) == clsType && b.getInt(mid + 4) == nameStr) return true;
        }
        return false;
    }

    // ── fields ───────────────────────────────────────────────────────────────────────────
    private static void scanStringFields(ByteBuffer b, String fieldName, boolean enumOnly, Set<String> out) {
        int stringIdsOff = b.getInt(0x3c);
        int typeIdsOff = b.getInt(0x44);
        int fieldIdsOff = b.getInt(0x54);
        int classDefsSize = b.getInt(0x60), classDefsOff = b.getInt(0x64);

        for (int c = 0; c < classDefsSize; c++) {
            int def = classDefsOff + c * 32;
            if (enumOnly && (b.getInt(def + 4) & 0x4000) == 0) continue;   // ACC_ENUM
            int classDataOff = b.getInt(def + 24);
            if (classDataOff == 0) continue;
            int[] pos = {classDataOff};
            int staticFields = uleb(b, pos), instanceFields = uleb(b, pos);
            uleb(b, pos); uleb(b, pos);                                  // method counts, not needed
            boolean hit = false;
            for (int pass = 0; pass < 2 && !hit; pass++) {
                int count = pass == 0 ? staticFields : instanceFields;
                int fieldIdx = 0;
                for (int i = 0; i < count; i++) {
                    fieldIdx += uleb(b, pos);                            // field_idx_diff
                    uleb(b, pos);                                        // access flags
                    int fid = fieldIdsOff + fieldIdx * 8;
                    int typeIdx = b.getShort(fid + 2) & 0xffff;
                    int nameIdx = b.getInt(fid + 4);
                    if (readString(b, b.getInt(stringIdsOff + nameIdx * 4)).equals(fieldName)
                            && typeDescriptor(b, stringIdsOff, typeIdsOff, typeIdx).equals("Ljava/lang/String;")) {
                        hit = true;
                        break;
                    }
                }
            }
            if (hit) addClass(b, def, stringIdsOff, typeIdsOff, out);
        }
    }

    // ── helpers ──────────────────────────────────────────────────────────────────────────
    private static String typeDescriptor(ByteBuffer b, int stringIdsOff, int typeIdsOff, int typeIdx) {
        return readString(b, b.getInt(stringIdsOff + b.getInt(typeIdsOff + typeIdx * 4) * 4));
    }

    private static void addClass(ByteBuffer b, int def, int stringIdsOff, int typeIdsOff, Set<String> out) {
        String d = typeDescriptor(b, stringIdsOff, typeIdsOff, b.getInt(def));
        if (d.length() > 2 && d.charAt(0) == 'L' && d.endsWith(";")) {
            out.add(d.substring(1, d.length() - 1).replace('/', '.'));
        }
    }

    private static int uleb(ByteBuffer b, int[] pos) {
        int result = 0, shift = 0, v;
        do {
            v = b.get(pos[0]++) & 0xff;
            result |= (v & 0x7f) << shift;
            shift += 7;
        } while ((v & 0x80) != 0);
        return result;
    }

    /** Skips the uleb128 utf16 length, then compares the NUL-terminated MUTF-8 bytes. */
    private static boolean stringEquals(ByteBuffer b, int off, byte[] want) {
        while ((b.get(off++) & 0x80) != 0) { /* skip uleb128 */ }
        for (byte w : want) if (b.get(off++) != w) return false;
        return b.get(off) == 0;
    }

    private static String readString(ByteBuffer b, int off) {
        while ((b.get(off++) & 0x80) != 0) { /* skip uleb128 */ }
        int end = off;
        while (b.get(end) != 0) end++;
        byte[] bytes = new byte[end - off];
        for (int i = 0; i < bytes.length; i++) bytes[i] = b.get(off + i);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
