-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
# Glance makes these by name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
