# JNI-backed sherpa-onnx model configuration fields are accessed by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclasseswithmembers class * { native <methods>; }
