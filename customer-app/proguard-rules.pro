# ProGuard / R8 rules for Rajveer Cafe Customer App
-keep class com.rajveercafe.core.common.** { *; }
-keep class com.rajveercafe.core.firebase.** { *; }
-keep class com.rajveercafe.core.database.** { *; }
-keep public class com.rajveercafe.core.firebase.CafeMessagingService { *; }

# Keep Firebase, Firestore, Auth, Functions & Credential Manager metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn io.grpc.**
