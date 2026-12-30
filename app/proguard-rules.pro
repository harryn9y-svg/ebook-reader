# Project-specific R8 rules. Add keep rules here only when a library requires them.

# Called from JNI by name.
-keepclasseswithmembernames class com.ann.ebookreader.book.NativeBooks { native <methods>; }

# Called from reader.js by name.
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
