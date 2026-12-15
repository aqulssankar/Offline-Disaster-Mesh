# Keep kotlinx.serialization & BouncyCastle classes intact
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.disastermesh.app.data.model.**$$serializer { *; }
-keepclassmembers class com.disastermesh.app.data.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.disastermesh.app.gossip.**$$serializer { *; }
-keep,includedescriptorclasses class com.disastermesh.app.security.**$$serializer { *; }
-keep,includedescriptorclasses class com.disastermesh.app.scenario.**$$serializer { *; }
-dontwarn org.bouncycastle.**
