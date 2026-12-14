# Caesar | قيصر

[العربية](#العربية) · [English](#english)

## العربية

**Caesar** مشغّل صوت وفيديو محلي لأندرويد 9 أو أحدث. فيه مكتبة ومجلدات، قائمة تشغيل، ترجمة، ومعادل صوت بـ10 نطاقات وإعدادات محفوظة. واجهته عربي وإنجليزي، ومن غير إعلانات أو حساب؛ الإنترنت مستخدم بس في الراديو والروابط المباشرة. المعادل جوه المشغّل، وتأثيره في تطبيقات تانية بيعتمد على دعم الموبايل والتطبيق.

**التثبيت:** نزّل `Caesar-v3.10.0.apk` من صفحة **Releases** بعد نشره، أو من مجلد `release-assets` في الحزمة. افتح الملف على أندرويد. لو أندرويد طلب السماح بالتثبيت من المصدر ده، اسمح مؤقتًا للتطبيق اللي فتحت منه الملف، وبعد التثبيت اقفل الإذن. سيب Play Protect شغّال. لو التوقيع مختلف، أندرويد مش هيسمح بالتحديث فوق النسخة الحالية؛ ماتحذفهاش قبل ما تعرف إن ده هيمسح إعداداتك المحفوظة.

**البناء:** افتح مجلد الكود في Android Studio، ثبّت **Android SDK 33** و**Build-Tools 33.0.2**، واختار **JDK 11** للـGradle. بعد المزامنة شغّل `./gradlew assembleDebug` (على ويندوز: `gradlew.bat assembleDebug`). مكان الملف: `app/build/outputs/apk/debug/app-debug.apk`.

## English

**Caesar** is a local audio and video player for Android 9 or later, with a folder library, playback queue, subtitles, a 10-band equalizer and saved presets. The interface supports Arabic and English. No ads or account; internet access is used only for internet radio and direct links. EQ support outside the built-in player varies by device and app.

**Install:** Download `Caesar-v3.10.0.apk` from **Releases** once published, or from the package's `release-assets` folder. Open it on Android and, if prompted, temporarily allow installation from the app that opened it. Turn that allowance off afterward and keep Play Protect on. If Android reports a different signing key, do not uninstall the current copy without knowing that uninstalling removes saved settings.

**Build:** Open this source folder in Android Studio. Install **Android SDK 33** and **Build-Tools 33.0.2**, set Gradle's JDK to **11**, then sync. Run `./gradlew assembleDebug` (`gradlew.bat assembleDebug` on Windows). Output: `app/build/outputs/apk/debug/app-debug.apk`.

**Signing / التوقيع:** The supplied APK is a debug-signed preview, not a production release. A local debug build is typically signed with a different key. Use a dedicated release key for production distribution. Keep the private key and passwords outside the repo. Updates require the same signing identity. النسخة المرفقة تجريبية. خَلّي مفتاح توقيع النشر وكلمات سره خارج المستودع.

**License / الترخيص:** No license has been selected for this source or its original assets. Third-party libraries retain their own licenses. لم يتم اختيار ترخيص للكود أو الأصول الأصلية؛ المكتبات الخارجية تحتفظ بتراخيصها.
