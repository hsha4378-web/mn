# Tesseract4Android uses JNI callbacks
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
# Room entities / DAOs are generated code
-keep class com.fawj3.cardreader.data.** { *; }
-dontwarn org.slf4j.**
# BouncyCastle: only the Ed25519 verifier is used; R8 strips the rest
-dontwarn org.bouncycastle.**
