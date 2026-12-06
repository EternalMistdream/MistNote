# MistNote R8 / ProGuard Keep Rules

# Keep core data models & enums used by JSON persistence and Markdown/Math AST serialization
-keep class com.mistdream.mistnote.data.** { *; }
-keep class com.mistdream.mistnote.markdown.EditorBlock { *; }
-keep class com.mistdream.mistnote.markdown.EditorBlock$** { *; }
-keep class com.mistdream.mistnote.markdown.ListKind { *; }
-keep class com.mistdream.mistnote.markdown.AlertKind { *; }
-keep class com.mistdream.mistnote.markdown.TableAlign { *; }
-keep class com.mistdream.mistnote.math.MathNode { *; }
-keep class com.mistdream.mistnote.math.MathNode$** { *; }
-keep class com.mistdream.mistnote.math.MathSlot { *; }

# Keep enum values()/valueOf() so dynamic enum lookups never fail under R8
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep FileProvider & AndroidX core components declared in AndroidManifest.xml
-keep class androidx.core.content.FileProvider { *; }
-keep class com.mistdream.mistnote.MainActivity { *; }

# Keep WebView @JavascriptInterface bridge methods (Mermaid renderer)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Kotlin metadata and coroutines internals safely
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault
-dontwarn kotlinx.coroutines.**
