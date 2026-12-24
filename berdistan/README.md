# بەردستان

یارییەکی جیهانی بلۆکی بۆ ئەندرۆید، بە ناو و وێنە و بوونەوەر و مۆسیقای تایبەتی خۆی، لە چیاکانی کوردستان.
هەموو وێنەکان بە کۆد کێشراون (`Tex.java`) و هەموو دەنگەکان بە کۆد دروست کراون (`tools/make_sounds.py`).

## دروستکردنی APK

پێویستت بە JDK 17 و Android SDK 35 هەیە (`ANDROID_HOME`).

    ./gradlew :android:assembleRelease

فایلەکە لە `android/build/outputs/apk/release/` دەبێت. بەبێ `BERDISTAN_KEYSTORE` و `BERDISTAN_KEY_PASS` بە کلیلی debug واژۆ دەکرێت.
کلیلی واژۆ لەم کۆگایەدا نییە و نابێت دابنرێت.

## بەشەکان

- `core`: هەموو یارییەکە (جیهان، یاسا، وێنەکێشان، ڕووکار)
- `android`: دەستپێکردن لەسەر مۆبایل
- `desktop`: تەنها بۆ تاقیکردنەوە: `Checks` یاساکان تاقی دەکاتەوە، `Shots` وێنەی شاشە دەگرێت

فۆنت: Vazirmatn (مۆڵەتی OFL، لە `assets/font/OFL.txt`).
