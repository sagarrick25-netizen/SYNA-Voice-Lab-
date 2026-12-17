# JNI-backed sherpa-onnx model configuration fields are accessed by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclasseswithmembers class * { native <methods>; }

# DhVaani JNI bridge: JNI entry-point symbols depend on this exact class and
# method name; the native engine calls back into DhvaaniProgressListener.
-keep class com.syna.voicelab.engine.DhVaaniNativeBridge { *; }
-keep interface com.syna.voicelab.engine.DhvaaniProgressListener { *; }
-keepclasseswithmembernames class com.syna.voicelab.engine.DhVaaniNativeBridge {
    native <methods>;
}
