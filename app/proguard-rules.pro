# Keep Media3, Room, and Shabeki entities cleanly during R8 optimization
-keep class androidx.media3.** { *; }
-keep class com.shabeki.player.data.db.** { *; }
-keep class com.shabeki.player.data.model.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
