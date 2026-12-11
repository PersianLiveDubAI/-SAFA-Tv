# SAFA TV Crystal 1.8.0 / Worker 5.3.0

پروژه Android با Kotlin، Jetpack Compose و AndroidX Media3.

## امکانات
- پخش فهرست‌های M3U/M3U8 از لینک، فایل محلی یا پوشه انتخابی.
- عدم بارگذاری شبکه‌ها یا کشورهای پیش‌فرض.
- پنل فهرست کانال‌ها در سمت چپ و پخش‌کننده بزرگ در سمت راست.
- پخش تمام‌صفحه افقی و بزرگ‌نمایی تصویر.
- تم شیشه‌ای کریستالی آبی-فیروزه‌ای با جزئیات طلایی.
- جست‌وجوی سریع و نشانگر آنتنی اتصال واقعی Gemini.
- کنترل مستقل صدای شبکه و صدای دوبله.
- ترجمه، تولید گفتار فارسی با API رسمی Gemini TTS و دوبله زنده از طریق Cloudflare Worker.
- بررسی سریع‌تر اتصال Gemini و جلوگیری از عقب‌افتادن صدای دوبله.
- کلید Gemini فقط در Secret سرور نگهداری می‌شود و داخل APK قرار نمی‌گیرد.

## انتشار Worker
فایل `worker.js` را روی Cloudflare Workers منتشر و Secret زیر را تنظیم کنید:

```bash
npx wrangler secret put GEMINI_API_KEY
npx wrangler deploy
```

آدرس Worker را در ثابت `WORKER_URL` در `MainActivity.kt` بررسی کنید. برای جزئیات بیشتر `DEPLOY_WORKER_FA.txt` را بخوانید.

## ساخت APK
در Android Studio پروژه را باز کنید یا workflow مربوط به GitHub Actions را اجرا کنید. در محیط آماده‌سازی این بسته، JavaScript Worker با `node --check` بررسی شده است؛ اما به علت در دسترس نبودن Android SDK/Gradle، ساخت APK نهایی در این محیط تأیید نشده است.
