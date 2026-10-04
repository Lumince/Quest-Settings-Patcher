package com.lumi.settingspatcher;

import android.content.pm.ApplicationInfo;

import java.util.ArrayList;
import java.util.List;

final class ShapeCheck {
    private ShapeCheck() {}

    static final class Result {
        String descriptor;      // route enum, e.g. X.0aI
        String builder;         // nav list builder, e.g. X.0aH
        String wrapper;         // nav row class, e.g. X.0ZW
        String gate;            // route visibility check, e.g. X.0aM (only needed when there is no adder)
        boolean adder;          // builder class has a direct "add Home row" method
        boolean hasHome;        // this Settings version has a Home page at all
        boolean travelOk;       // Settings still asks Meta's PreferencesManager for "project_dubai_opted_in"

        /** Enough to hook: the route list and its builder exist. */
        boolean navOk() { return descriptor != null && builder != null; }
        boolean metaAiOk() { return navOk() && wrapper != null; }
        boolean homeOk() { return navOk() && wrapper != null && (adder || gate != null); }
    }

    static Result run(ApplicationInfo ai) {
        return run(DexScan.apksOf(ai));
    }

    static Result run(List<String> apks) {
        Result r = new Result();
        r.travelOk = !DexScan.classesReferencing(apks, "project_dubai_opted_in").isEmpty()
                && DexScan.hasMethodRef(apks, "com.oculus.os.PreferencesManager", "getInteger");
        List<String> voice = DexScan.classesReferencing(apks, "/voice_commands");
        List<String> home = DexScan.classesReferencing(apks, "/home");

        List<String> enums = DexScan.classesWithStringField(apks, "uri", true);
        for (String n : voice) {
            if (enums.contains(n)) { r.descriptor = n; break; }
        }
        if (r.descriptor == null) return r;
        r.hasHome = home.contains(r.descriptor);
        final String descD = "L" + r.descriptor.replace('.', '/') + ";";

        List<String> builders = DexScan.classesWithMethod(apks, null, new DexScan.ProtoMatcher() {
            @Override public boolean matches(String ret, List<String> p) {
                return "Ljava/util/List;".equals(ret) && p.size() == 3
                        && "Landroid/content/Context;".equals(p.get(0))
                        && "Lcom/oculus/os/q4b/mma/MMAControls;".equals(p.get(2));
            }
        });
        for (String n : builders) {
            if (!voice.contains(n)) { r.builder = n; break; }
        }
        if (r.builder == null && !builders.isEmpty()) r.builder = builders.get(0);

        if (r.builder != null) {
            List<String> adders = DexScan.classesWithMethod(apks, null, new DexScan.ProtoMatcher() {
                @Override public boolean matches(String ret, List<String> p) {
                    return "V".equals(ret) && p.size() == 3 && "Landroid/content/Context;".equals(p.get(0))
                            && descD.equals(p.get(1)) && "Ljava/util/AbstractCollection;".equals(p.get(2));
                }
            });
            r.adder = adders.contains(r.builder);
        }

        if (r.hasHome) {
            List<String> gates = DexScan.classesWithMethod(apks, null, new DexScan.ProtoMatcher() {
                @Override public boolean matches(String ret, List<String> p) {
                    return "Z".equals(ret) && p.size() == 2 && "Landroid/content/Context;".equals(p.get(0))
                            && "Ljava/lang/String;".equals(p.get(1));
                }
            });
            for (String n : home) {
                if (!n.equals(r.descriptor) && gates.contains(n)) { r.gate = n; break; }
            }
        }

        List<String> wrappers = DexScan.classesWithMethod(apks, "<init>", new DexScan.ProtoMatcher() {
            @Override public boolean matches(String ret, List<String> p) {
                return "V".equals(ret) && p.size() == 1 && descD.equals(p.get(0));
            }
        });
        if (!wrappers.isEmpty()) r.wrapper = wrappers.get(0);
        return r;
    }

    /** Short one-line summary for logs and the offline report. */
    static String describe(Result r) {
        String travel = " travel=" + r.travelOk;
        if (r.descriptor == null) return "descriptor=NONE" + travel;
        return "descriptor=" + r.descriptor + " builder=" + r.builder + " wrapper=" + r.wrapper
                + " home=" + (r.hasHome ? (r.adder ? "adder" : r.gate != null ? "gate " + r.gate : "MISSING") : "n/a")
                + travel;
    }

}
