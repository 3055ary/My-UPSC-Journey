# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# PdfBox-Android optional JPEG2000 (JPXDecode) codec:
# PyqPdfImporter uses PDFBox strictly for text extraction (PDFTextStripper) and uses
# Android's native PdfRenderer (PDFium) for page bitmap rendering. JPXFilter guards
# JP2Decoder via Class.forName(...) and throws MissingImageReaderException if absent.
-dontwarn com.gemalto.jp2.JP2Decoder
-dontwarn com.gemalto.jp2.JP2Encoder

# Preserve PdfBox-Android runtime reflection & filter/security classes
-keep class com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { *; }
-keep class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler {
    public <init>(...);
}
-keep class com.tom_roush.pdfbox.filter.Filter { *; }
-keep class * extends com.tom_roush.pdfbox.filter.Filter { *; }

-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.example.** { *; }
-keepclassmembers class com.example.ui.navigation.** { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve Firestore POJOs & Keep-annotated data models
-keep @androidx.annotation.Keep class com.example.** { *; }
-keepclassmembers @androidx.annotation.Keep class com.example.** { *; }

# Strip verbose/debug/info logs from release builds (keep warnings & errors)
# so future debug logging can never leak into publicly distributed APKs.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve WorkManager CoroutineWorker classes instantiated via reflection
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}


