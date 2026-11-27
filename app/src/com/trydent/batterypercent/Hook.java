package com.trydent.batterypercent;

import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * SystemUI: hides the battery glyph in BatteryMeterView (status bar, QS header, lock screen) and
 * keeps the percentage. The percentage text is green while charging and yellow in Battery Saver;
 * otherwise it keeps SystemUI's normal tint. Darker shades are used on light status bars.
 */
public class Hook extends XposedModule {
    static final String TAG = "BatteryPercentOnly";
    static final String SYSTEMUI = "com.android.systemui";
    static final String BMV = "com.android.systemui.battery.BatteryMeterView";
    static final String BMVC_CALLBACK = "com.android.systemui.battery.BatteryMeterViewController$3";

    // Charging green / Battery Saver yellow; *_DARK for light backgrounds (dark text).
    static final int GREEN = 0xFF4CD964, GREEN_DARK = 0xFF1E8E3E;
    static final int YELLOW = 0xFFFFD60A, YELLOW_DARK = 0xFFB06000;

    private String processName;
    private Field fIcon, fPercent, fTextColor, fPowerSave;
    private Method mIsCharging;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        processName = param.getProcessName();
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!SYSTEMUI.equals(param.getPackageName()) || !SYSTEMUI.equals(processName)) return;
        try {
            install(param.getClassLoader());
            log(Log.INFO, TAG, "battery hooks installed");
        } catch (Throwable t) {
            log(Log.WARN, TAG, "install failed", t);
        }
    }

    private void install(ClassLoader cl) throws Exception {
        Class<?> bmv = cl.loadClass(BMV);
        fIcon = field(bmv, "mBatteryIconView");
        fPercent = field(bmv, "mBatteryPercentView");
        fTextColor = field(bmv, "mTextColor");
        fPowerSave = field(bmv, "mPowerSaveEnabled");
        mIsCharging = bmv.getDeclaredMethod("isCharging");
        mIsCharging.setAccessible(true);

        // Every place the glyph is (re)sized or the text is (re)created or recolored.
        for (Constructor<?> c : bmv.getDeclaredConstructors()) after(c);
        after(bmv.getDeclaredMethod("scaleBatteryMeterViews"));
        after(bmv.getDeclaredMethod("innerUpdateShowPercent"));
        after(bmv.getDeclaredMethod("updateColors", int.class, int.class, int.class));
        after(bmv.getDeclaredMethod("onBatteryLevelChanged", int.class, boolean.class));
        after(bmv.getDeclaredMethod("onBatteryUnknownStateChanged", boolean.class));
        try {
            after(bmv.getDeclaredMethod("onIsIncompatibleChargingChanged", boolean.class));
        } catch (NoSuchMethodException ignored) {
        }

        // Battery Saver toggles only set the view's field from the controller's callback.
        Class<?> cb = cl.loadClass(BMVC_CALLBACK);
        Class<?> ctrl = cl.loadClass("com.android.systemui.battery.BatteryMeterViewController");
        Field outer = null;  // synthetic outer reference; R8 may rename this$0, so match by type
        for (Field f : cb.getDeclaredFields()) {
            if (f.getType() == ctrl) { f.setAccessible(true); outer = f; break; }
        }
        if (outer == null) throw new NoSuchFieldException(BMVC_CALLBACK + " outer ref");
        final Field outerF = outer;
        Field mView = field(cl.loadClass("com.android.systemui.util.ViewController"), "mView");
        hook(cb.getDeclaredMethod("onPowerSaveChanged", boolean.class))
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                    Object r = chain.proceed();
                    Object view = mView.get(outerF.get(chain.getThisObject()));
                    if (bmv.isInstance(view)) apply(view);
                    return r;
                });
    }

    private void after(Executable e) {
        hook(e).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object r = chain.proceed();
            apply(chain.getThisObject());
            return r;
        });
    }

    private void apply(Object v) throws Exception {
        View icon = (View) fIcon.get(v);
        if (icon != null && icon.getVisibility() != View.GONE) icon.setVisibility(View.GONE);

        TextView pct = (TextView) fPercent.get(v);
        if (pct == null) return;
        if (pct.getPaddingStart() != 0) {
            pct.setPaddingRelative(0, pct.getPaddingTop(), pct.getPaddingEnd(), pct.getPaddingBottom());
        }
        int base = fTextColor.getInt(v);
        boolean lightBg = base != 0 && Color.luminance(base) < 0.5f;
        int color;
        if ((boolean) mIsCharging.invoke(v)) color = lightBg ? GREEN_DARK : GREEN;
        else if (fPowerSave.getBoolean(v)) color = lightBg ? YELLOW_DARK : YELLOW;
        else if (base != 0) color = base;
        else return;
        if (pct.getCurrentTextColor() != color) pct.setTextColor(color);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }
}
