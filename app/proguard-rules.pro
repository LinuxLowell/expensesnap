# ExpenseSnap R8 keep rules (Phase 10).
#
# Release minification is currently DISABLED (isMinifyEnabled = false in
# app/build.gradle.kts); these rules are inert until Phase 12 turns it on,
# and exist so that flipping the switch cannot silently break OCR, the
# database, or the chart.

# --- Tesseract4Android (JNI) ---------------------------------------------
# The native library resolves Java classes and calls back into them by name;
# renaming or stripping them breaks OCR at runtime only.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
# Never rename anything that declares a native method — JNI registration is
# by exact name.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# --- Room ------------------------------------------------------------------
# Room ships consumer rules with the AAR; this only guards the generated
# _Impl lookup, which resolves the implementation class by name.
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- MPAndroidChart ---------------------------------------------------------
# Chart animations drive phaseX/phaseY via ObjectAnimator reflection.
-keep class com.github.mikephil.charting.animation.ChartAnimator { *; }
-dontwarn com.github.mikephil.charting.**

# --- Jetpack Compose --------------------------------------------------------
# Compose is fully R8-compatible and needs no keep rules; the libraries'
# consumer rules handle the rest. Listed here so the Phase 10 audit shows it
# was considered, not forgotten.

# --- NFR-1 note --------------------------------------------------------------
# No rules exist for any HTTP client, socket library, or analytics SDK
# because none are present in the dependency tree (verified in Phase 10).
