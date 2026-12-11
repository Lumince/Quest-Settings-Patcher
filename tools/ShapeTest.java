package com.lumi.settingspatcher;

import java.util.Arrays;

/**
 * Offline support check: runs the same ShapeCheck the app uses over one or more SettingsPanelApp APKs, so a new
 * firmware can be checked before anyone installs it.  Not part of the Gradle build.
 *
 *   javac -cp <android.jar> -d out app/src/main/java/com/lumi/settingspatcher/DexScan.java \
 *         app/src/main/java/com/lumi/settingspatcher/ShapeCheck.java tools/ShapeTest.java
 *   java  -cp out:<android.jar> com.lumi.settingspatcher.ShapeTest SettingsPanelApp-v210.apk
 *
 * "nav=false" means the route enum or the nav builder was not found (unsupported); "metaAi=false" or
 * "home=false" mean that one feature can't be patched on that build; "home=n/a" means the build has no Home page; "travel=false" means the Travel Mode preference is gone.
 */
public class ShapeTest {
    public static void main(String[] a) {
        for (String apk : a) {
            ShapeCheck.Result r = ShapeCheck.run(Arrays.asList(apk));
            System.out.println(apk.substring(apk.lastIndexOf('/') + 1) + "  nav=" + r.navOk()
                    + " metaAi=" + r.metaAiOk() + " home=" + (r.hasHome ? r.homeOk() : "n/a") + " travel=" + r.travelOk
                    + "  " + ShapeCheck.describe(r));
        }
    }
}
