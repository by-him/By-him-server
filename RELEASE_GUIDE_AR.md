# دليل نشر BY HIM Android

## ما الذي تم الحفاظ عليه؟
- تم الإبقاء على `IntroView.kt` وموارد الواجهة كما هي.
- بقي `applicationId` هو `com.byhim.app` و`minSdk` هو 26 و`targetSdk` هو 34.
- لم يعد التطبيق يمسح SharedPreferences أو يحذف `photo.png` عند التشغيل.

## أسرار GitHub المطلوبة
في Repository → Settings → Secrets and variables → Actions أضف الأسرار التالية (قيمها لا تُكتب في الملفات):
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

يجب أن تكون قيمة `ANDROID_KEYSTORE_BASE64` هي Base64 لملف PKCS12 نفسه، وأن تكون الأسرار الثلاثة الأخرى مطابقة للمفتاح الجديد. لا ترفع ملف P12 أو PEM إلى المستودع.

## نشر إصدار
1. ارفع محتويات مجلد `byhim` إلى جذر المستودع، مع الاحتفاظ بمجلد `.github/workflows`.
2. تأكد أن الأسرار الأربعة موجودة في إعدادات المستودع.
3. شغّل `BY HIM Android Release` من Actions → Run workflow، واكتب الإصدار برقمين بعد النقطة (`1.05`، `1.10`، `1.50`) ويكون أعلى من المنشور.
4. أو ادفع Tag بنفس الصيغة مثل `v1.10`. الـ Tag بينشر على قناة التجربة بس، وبعدها شغّل `Promote test release to everyone`.

لتجربة نسخة `test`: نزّلها يدويًا من `https://by-him-download-94px.vercel.app/app/ByHim-v<versionCode>.apk` وثبّتها، وبعدين اعمل Promote.
5. `1.10` ينتج `versionCode=11000` و`versionName=1.10`.
6. عند نجاحه ستجد APK و`update.json` و`SHA256SUMS` في GitHub Release.

لا تعِد استخدام رقم `versionCode` سبق نشره. يجب أن يكون كل إصدار أعلى من السابق.

## شرط أساسي للتحديث داخل التطبيق
التطبيق يطلب هذا الملف من:
`https://github.com/by-him/By-him-server/releases/latest/download/update.json`

ويحمّل APK من الرابط الموجود في `apkUrl`. هذا المسار لا يعمل من التطبيق إذا كان المستودع أو الـ Release خاصًا؛ لا يمكن تضمين GitHub Personal Access Token بأمان داخل APK. قبل تفعيل التحديث للمستخدمين، اجعل مستودع التوزيع والـ Releases والـ Assets عامة، أو استضف `update.json` وملفات APK على خدمة تنزيل عامة عبر HTTPS ثم حدّث `UPDATE_URLS` في `UpdateManager.kt`.

## التثبيت والتوافق
- Android يعرض مثبت الحزم الرسمي ويطلب موافقة المستخدم.
- قد يطلب Android السماح بالتثبيت من BY HIM.
- التحديث يحافظ على بيانات التطبيق إذا ظل `applicationId` والتوقيع ثابتين.
- إذا كان التطبيق المثبت حاليًا موقّعًا بشهادة مختلفة عن المفتاح الجديد، فلن يقبل Android التحديث فوقه. اختبر بصمة شهادة التطبيق المثبت قبل أول نشر، ولا تحذف التطبيق القديم إذا كانت بياناته مهمة.

## التحقق
Workflow يتحقق من توقيع APK بواسطة `apksigner` ويحسب SHA-256 قبل نشره. لا تعتبر الإصدار ناجحًا إلا إذا اكتملت كل خطوات Actions وظهرت الملفات في Release. لم يتم تنفيذ بناء Android فعلي في بيئة إعداد هذه الحزمة.

## HIM DEV (نسخة المطوّر)
- تطبيق منفصل (`com.byhim.app.dev`) بيتثبت جنب BY HIM ومابيأثرش على الطلبة.
- أول مرة: نزّل `https://github.com/by-him/By-him-server/releases/download/him-dev/HimDev.apk`.
- أي push على branch `dev` (أو Run workflow على `HIM DEV`) بيطلع تحديث جديد ليه.
- الرابط مش سري: أي حد يعرفه يقدر ينزّل النسخة.
