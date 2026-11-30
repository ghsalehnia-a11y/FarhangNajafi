# فرهنگ نجفی (Farhang Najafi)

پروژه اندروید و دسکتاپ فرهنگ نجفی (Kotlin Multiplatform + Compose + SQLDelight).

## ساخت APK از طریق GitHub (بدون نصب Android Studio روی رایانه)

1. در GitHub یک مخزن جدید بسازید؛ مثلاً با نام `FarhangNajafi`.
2. فایل ZIP آماده‌شده را از حالت فشرده خارج کنید.
3. تمام محتویات داخل پوشه `FarhangNajafi-GitHub-Ready` را مستقیماً در ریشه مخزن GitHub بارگذاری کنید. دقت کنید خود پوشه‌ی اضافه‌ای دور فایل‌ها قرار نگیرد.
4. پس از بارگذاری، در صفحه مخزن وارد زبانه **Actions** شوید.
5. گردش‌کار **Build Android APK and Windows installers** را باز کنید.
6. اگر اجرای خودکار با بارگذاری فایل‌ها آغاز نشده است، روی **Run workflow** و سپس دکمه سبز **Run workflow** بزنید.
7. پس از پایان موفق کار (علامت سبز)، همان اجرای workflow را باز کنید.
8. پایین صفحه در بخش **Artifacts** روی `FarhangNajafi-Android-APK` کلیک کنید تا ZIP حاوی APKها دانلود شود.
9. ZIP دانلودشده را باز کنید. برای نصب و آزمایش معمولاً فایل `composeApp-debug.apk` مناسب است؛ فایل release نیز با کلید debug امضا شده و برای تست قابل نصب است.

## خروجی‌ها

- Debug APK: `composeApp/build/outputs/apk/debug/`
- Release APK: `composeApp/build/outputs/apk/release/`
- Windows MSI/EXE: در صورت موفقیت job ویندوز، در Artifact جداگانه قرار می‌گیرند.

## نکته فنی

این مخزن با Gradle 8.9 و JDK 17 ساخته می‌شود. فایل workflow، Gradle را روی runner گیت‌هاب نصب می‌کند؛ بنابراین نبودن فایل `gradlew` در بسته مانع اجرای این workflow نیست. برای انتشار عمومی/فروشگاه، باید امضای اختصاصی release تنظیم شود؛ نسخه فعلی release با debug signing ساخته می‌شود.
