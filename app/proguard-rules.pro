# Keep domain models used by kotlinx.serialization
-keepattributes *Annotation*,InnerClasses
-keepclassmembers class kotlinx.serialization.json.** { *; }

-keep,includedescriptorclasses class com.furki.kart38app.domain.model.** { *; }
-keep,includedescriptorclasses class com.furki.kart38app.data.network.Kart38HtmlParser$** { *; }
-keep,includedescriptorclasses class com.furki.kart38app.data.network.Kart38CookieJar$** { *; }

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup
-dontwarn org.jsoup.**

# osmdroid
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
