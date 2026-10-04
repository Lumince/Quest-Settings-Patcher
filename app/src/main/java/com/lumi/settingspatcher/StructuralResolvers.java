package com.lumi.settingspatcher;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.List;

/** Finds the obfuscated targets by SHAPE instead of by name */
final class StructuralResolvers {
    private StructuralResolvers() {}

    private static final String TAG = "SettingsPatcher";

    private static final String MMA_CONTROLS = "Lcom/oculus/os/q4b/mma/MMAControls;";
    private static final String CONTEXT = "Landroid/content/Context;";

    // ── Settings nav ──────────────────────────────────────────────────────────────────────

    static MainHook.VersionConfig resolveNav(ClassLoader cl, ApplicationInfo ai) {
        long t0 = System.nanoTime();
        try {
            // descriptor enum
            List<String> voice = DexScan.classesReferencing(ai, "/voice_commands");
            List<String> home = DexScan.classesReferencing(ai, "/home");
            Class<?> desc = null;
            for (String n : voice) {
                Class<?> c = load(cl, n);
                if (c == null || !c.isEnum()) continue;
                if (stringField(c, "uri") == null) continue;
                desc = c;
                break;
            }
            if (desc == null) {
                Log.w(TAG, "STRUCT-NAV: no enum with a 'uri' field references /voice_commands ("
                        + voice.size() + " candidate class(es)) - falling back to the version table");
                return null;
            }
            boolean hasHome = home.contains(desc.getName());
            String descTypeName = desc.getName();
            String descDesc = "L" + descTypeName.replace('.', '/') + ";";

            // builder (+ adder)
            List<String> builderCands = DexScan.classesWithMethod(ai, null, new DexScan.ProtoMatcher() {
                @Override public boolean matches(String ret, List<String> p) {
                    return "Ljava/util/List;".equals(ret) && p.size() == 3
                            && CONTEXT.equals(p.get(0)) && MMA_CONTROLS.equals(p.get(2));
                }
            });
            Class<?> builderClass = null;
            Method builder = null;
            // Several builds also have a thin wrapper with the same signature that only forwards to the real
            // builder (v204: X.1qS.A02 -> X.1qV.A00).  The wrapper sits in the route-string class, the real
            // builder does not, so prefer candidates that do NOT contain "/voice_commands".
            for (int pass = 0; pass < 2 && builder == null; pass++) {
                for (String n : builderCands) {
                    if ((pass == 0) == voice.contains(n)) continue;
                    Class<?> c = load(cl, n);
                    if (c == null) continue;
                    Method m = findBuilder(c);
                    if (m != null) { builderClass = c; builder = m; break; }
                }
            }
            if (builder == null) {
                Log.w(TAG, "STRUCT-NAV: no static (Context, ?, MMAControls) -> List method found ("
                        + builderCands.size() + " candidate class(es)) - falling back to the version table");
                return null;
            }

            String adderName = null;
            for (Method m : declared(builderClass)) {
                Class<?>[] p = params(m);
                if (p != null && Modifier.isStatic(m.getModifiers()) && m.getReturnType() == void.class
                        && p.length == 3 && p[0] == Context.class && p[1] == desc
                        && p[2] == AbstractCollection.class) {
                    adderName = m.getName();
                    break;
                }
            }

            // gate (only needed when there is no adder)
            String gateClass = null, gateMethod = null;
            if (hasHome && adderName == null) {
                for (String n : home) {
                    if (n.equals(descTypeName)) continue;
                    Class<?> c = load(cl, n);
                    if (c == null || c.isEnum()) continue;
                    for (Method m : declared(c)) {
                        Class<?>[] p = params(m);
                        if (p != null && Modifier.isStatic(m.getModifiers()) && m.getReturnType() == boolean.class
                                && p.length == 2 && p[0] == Context.class && p[1] == String.class) {
                            // prefer the one that also knows /voice_commands (the same route-gate class)
                            if (gateClass == null || voice.contains(n)) { gateClass = n; gateMethod = m.getName(); }
                        }
                    }
                    if (gateClass != null && voice.contains(gateClass)) break;
                }
            }

            // wrapper (one nav row)
            final String ctorParam = descDesc;
            List<String> wrapperCands = DexScan.classesWithMethod(ai, "<init>", new DexScan.ProtoMatcher() {
                @Override public boolean matches(String ret, List<String> p) {
                    return "V".equals(ret) && p.size() == 1 && ctorParam.equals(p.get(0));
                }
            });
            String wrapperClass = null, wrapperField = null;
            for (String n : wrapperCands) {
                Class<?> c = load(cl, n);
                if (c == null) continue;
                for (Field f : fields(c)) {
                    if (f.getType() == desc && !Modifier.isStatic(f.getModifiers())) {
                        wrapperClass = n;
                        wrapperField = f.getName();
                        break;
                    }
                }
                if (wrapperClass != null) break;
            }

            Class<?>[] bp = params(builder);
            MainHook.VersionConfig cfg = new MainHook.VersionConfig(
                    builderClass.getName(), builder.getName(), bp[1].getName(),
                    wrapperClass, descTypeName, hasHome ? "uri" : null,
                    gateClass, gateMethod, adderName, wrapperField);
            Log.i(TAG, "STRUCT-NAV: builder=" + builderClass.getName() + "." + builder.getName()
                    + " descriptor=" + descTypeName + " wrapper=" + wrapperClass + "." + wrapperField
                    + " home=" + hasHome + " adder=" + adderName
                    + " gate=" + gateClass + "." + gateMethod
                    + " (" + (System.nanoTime() - t0) / 1_000_000 + " ms)");
            return cfg;
        } catch (Throwable t) {
            Log.e(TAG, "STRUCT-NAV: resolver failed - falling back to the version table", t);
            return null;
        }
    }

    private static Method findBuilder(Class<?> c) {
        for (Method m : declared(c)) {
            Class<?>[] p = params(m);
            if (p != null && Modifier.isStatic(m.getModifiers()) && List.class.isAssignableFrom(m.getReturnType())
                    && p.length == 3 && p[0] == Context.class
                    && "com.oculus.os.q4b.mma.MMAControls".equals(p[2].getName())) {
                return m;
            }
        }
        return null;
    }

    // ── reflection helpers (never throw) ──────────────────────────────────────────────────

    private static Class<?> load(ClassLoader cl, String name) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method[] declared(Class<?> c) {
        try {
            return c.getDeclaredMethods();
        } catch (Throwable t) {
            return new Method[0];
        }
    }

    private static Field[] fields(Class<?> c) {
        try {
            return c.getDeclaredFields();
        } catch (Throwable t) {
            return new Field[0];
        }
    }

    private static Class<?>[] params(Method m) {
        try {
            return m.getParameterTypes();
        } catch (Throwable t) {
            return null;
        }
    }

    private static Field stringField(Class<?> c, String name) {
        for (Field f : fields(c)) {
            if (f.getName().equals(name) && f.getType() == String.class) return f;
        }
        return null;
    }
}
