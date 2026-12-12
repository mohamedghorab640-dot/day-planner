# جدول اليوم — Day Planner

تطبيق أندرويد أصلي بالعربي (Kotlin + Jetpack Compose) بيكتب فيه محمد المواعيد والحاجات اللي وراه، والتطبيق يرتبها في جدول لليوم كله ويذكّره بيها بصوت عربي.

## التطبيق بيعمل إيه؟
- إضافة حاجة: الاسم، التاريخ (بيفتح على تاريخ النهاردة وممكن يتغيّر)، وقت البداية من قوائم منسدلة (الساعة 1–12، الدقيقة 00–59، صباحًا/مساءً)، المدة (15/30/45/60/90/120 دقيقة)، الأهمية (عادية/مهمة/عاجلة)، ملحوظة اختيارية، وتذكير مبكر (0/5/10/15/30/60 دقيقة قبلها).
- الشاشة الرئيسية هي جدول اليوم: الحاجات مرتبة بوقت البداية ثم الأهمية، وكل حاجة باين وقتها من البداية للنهاية ولون أهميتها وحالتها (خلصت ولا لسه).
- بين الحاجات بيظهر «وقت فاضي: X دقيقة» لو فيه فجوة، ولو حاجتين اتداخلوا في الوقت بيظهر تحذير «تعارض» بالأحمر.
- فوق الجدول ملخص: عدد الحاجات، اللي خلص، اللي جاي، وأقرب حاجة جاية.
- التنقل بين الأيام: اليوم السابق / النهاردة / اليوم التالي، وتعديل وحذف وتعليم الحاجة إنها خلصت.
- التذكير: منبه دقيق عند وقت البداية، وتذكير مبكر اختياري قبلها. لما يرن، بيشغّل نغمة وينطق اسم الحاجة بالعربي بصوت أندرويد الأصلي («حان الآن ميعاد ...») وبيكرر النطق كل 10 ثواني طول ما هو بيرن، مش مرة واحدة.
- بيرن حتى والتطبيق مقفول والتليفون مقفول: خدمة أمامية + شاشة منبه فوق شاشة القفل فيها أزرار «خلصتها» و«غفوة 10 دقايق» و«انطق الاسم تاني». وبعد إعادة تشغيل التليفون، المنبهات بتتجدول تاني لوحدها.
- الشكل زي نسخة الويب اللي جرّبها محمد: خلفية خضرا غامقة وكروت أفتح وبرتقالي للاختيارات، ساعة حية، وكارت «اللي جاية».
- صوت رنة التنبيه: 8 رنات (جرس، رنة تليفون، لحن جميل، نغمة هادية، تغريد عصافير، منبّه، منبّه قوي، صفّارة) مولّدة بالكود من غير ملفات صوت؛ دوس على أي رنة تسمعها وتختارها، وهي اللي هيرن بيها كل تنبيه.
- إضافة جماعية: اكتب كل اللي وراك مرة واحدة، كل حاجة في سطر بالوقت (زي «اجتماع الساعة 3 العصر»)، والتطبيق يفهم الوقت ويرتّبهم في الجدول.
- شغال أوفلاين بالكامل: البيانات في قاعدة Room على التليفون بس، من غير سيرفر ولا حساب ولا مفاتيح API.
- ملحوظة: لو التليفون مطفي خالص المنبه مش هيرن، ولازم يكون في التليفون صوت عربي في محرك تحويل النص لكلام (Text-to-Speech) عشان النطق يبقى بالعربي.

## التقنية
- Kotlin، Jetpack Compose بواجهة عربي RTL، Room، minSdk 26، targetSdk/compileSdk 34.
- الحزمة: `com.mohamed.dayplanner`، الإصدار 1.1 (versionCode 2).
- المنبهات بـ `AlarmManager.setAlarmClock()`، والرنين والنطق في خدمة أمامية (`AlarmService`)، وشاشة المنبه `AlarmActivity`، وإعادة الجدولة بعد الإقلاع في `BootReceiver`.

## البناء على GitHub Actions (زي المنبه وتنبيه)
1. اعمل مستودع جديد على GitHub اسمه **day-planner**، وخليه Public، وما تعلّمش على Add a README.
2. فك ضغط ملف المشروع على اللاب، وارفع **محتويات** المجلد (الملفات والمجلدات اللي جواه: `app` و`gradle` وملفات الجذر)، مش ملف الـ zip نفسه ومش مجلد زيادة حوالين المحتويات. المسارات الصح تبدأ بـ `app/`.
3. ملحوظة مهمة: مجلد `.github` بيبقى مخفي في الرفع من الويب، فغالبًا مش هيظهر في المستودع. اعمله يدويًا:
   - دوس **Add file** ← **Create new file**.
   - في خانة الاسم اكتب بالظبط: `.github/workflows/build-apk.yml` (خد بالك من **النقطة** قبل github).
   - انسخ المحتوى اللي تحت ده كله وحطه في الصندوق الكبير، وبعدين دوس **Commit changes**.

```yaml
# GitHub Actions cloud build — builds the debug APK online,
# so Mohamed can install the app without downloading Android Studio.
# It runs on every push to main/master, and can also be started
# manually from the GitHub website (Actions tab -> Build APK -> Run workflow).
# The project has no gradlew wrapper script bundled, so this workflow
# installs Gradle 8.7 itself (the version in gradle/wrapper/gradle-wrapper.properties)
# via gradle/actions/setup-gradle, and JDK 17 (the version the project needs).
name: Build APK

on:
  push:
    branches: [main, master]
  workflow_dispatch:

jobs:
  build:
    name: Build debug APK (Day Planner)
    runs-on: ubuntu-latest
    steps:
      - name: Download the project files
        uses: actions/checkout@v4

      - name: Install JDK 17 (Temurin)
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"

      - name: Install Gradle 8.7
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.7"

      - name: Build the debug APK
        run: gradle assembleDebug --stacktrace

      - name: Upload the APK so it can be downloaded
        uses: actions/upload-artifact@v4
        with:
          name: app-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
```

4. افتح تبويب **Actions** واستنى تشغيلة **Build APK** تخلص بعلامة صح خضرا ✅.
5. افتح التشغيلة، وانزل عند **Artifacts**، ونزّل **app-debug-apk**، وفك ضغطه هيطلع `app-debug.apk` — ده ملف التثبيت.

## التثبيت والتجربة
1. انقل `app-debug.apk` للتليفون وثبّته (اسمح بالتثبيت من مصدر غير معروف لو طلب).
2. افتح التطبيق واسمح بالأذونات اللي بيطلبها أو اللي بتظهر في بطاقات الشاشة الرئيسية: الإشعارات، المنبهات الدقيقة، تجاهل تحسين البطارية، وتنبيه ملء الشاشة.
3. للتجربة: اعمل حاجة بعد دقيقتين من دلوقتي، واحفظها، واقفل التطبيق واقفل شاشة التليفون، واستنى — لازم المنبه يرن وينطق اسم الحاجة بالعربي ويكرره كل 10 ثواني لحد ما تدوس «خلصتها» أو «غفوة 10 دقايق».
4. جرّب كمان تذكير مبكر قبلها بـ 5 دقائق، وحاجتين متداخلين في الوقت عشان تشوف تحذير التعارض، وفجوة بين حاجتين عشان تشوف «وقت فاضي».
