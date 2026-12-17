# keep the methods the game page calls through window.Android
-keepclassmembers class com.mn.monsters.MainActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
