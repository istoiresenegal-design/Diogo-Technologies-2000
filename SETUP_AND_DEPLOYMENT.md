# SMS Sync — دليل الإعداد والنشر (Setup & Deployment Guide)

## 1. بنية المشروع
- `app/`: تطبيق Android الأصلي (Kotlin + Jetpack Compose + Material 3 + Room + WorkManager + Firebase Auth & Firestore).
- `admin-dashboard/`: لوحة التحكم الإدارية عبر الويب (React + TypeScript + Tailwind CSS).
- `functions/`: دوال Firebase Cloud Functions للتحقق الخلفي من دور المسؤول `ADMIN` وإدارة الأجهزة.
- `firestore.rules` و `firebase-blueprint.json`: قواعد الأمان ومخطط قاعدة البيانات.
- `firestore.test.js`: اختبارات أمان Firestore على المحاكي المحلي (Port `8085`).

## 2. بيانات Firebase المفعّلة
- **Project ID:** `gen-lang-client-0569360787`
- **Firestore Database ID:** `ai-studio-android-smssyncc-1e5a27ed-599e-49dd-8a0d-73989657ccdb`
- **Admin Email (Verified):** `tiktokamadou2000@gmail.com`

## 3. المصادقة والأمان (RBAC)
- تطبيق Android يستخدم **Google Sign-In عبر Jetpack Credential Manager** (موفّر المصادقة المُفعّل تلقائيًا في هذه البيئة).
- لتفعيل **Email/Password** لحسابات إضافية لاحقًا على جهازك الخارجي، يمكنك تفعيل مزوّد البريد وكلمة المرور من **Firebase Console → Authentication → Sign-in method**.
- يتم التحقق من دور `ADMIN` في `firestore.rules` و `functions/src/index.ts` عبر:
  - البريد الإلكتروني الموثّق `tiktokamadou2000@gmail.com` (`email_verified == true`)
  - سجل `/admins/{uid}` المُدار من الخادم الخلفي فقط (مغلق أمام العملاء).
- لا يستطيع أي مستخدم `DEVICE_USER` قراءة محتوى الرسائل المتزامنة في السحابة؛ الصلاحية حصرية لـ `ADMIN`.

## 4. تشغيل اختبارات قواعد الأمان
```bash
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## 5. نشر Cloud Functions
```bash
cd functions
npm install
npm run build
firebase deploy --only functions
```

## 6. تشغيل ونشر لوحة التحكم الإدارية (Web Admin Dashboard)
```bash
cd admin-dashboard
cp .env.example .env
# املأ VITE_FIREBASE_API_KEY و VITE_FIREBASE_APP_ID من Firebase Console → Project Settings
npm install
npm run dev      # التشغيل المحلي
npm run build    # بناء نسخة الإنتاج في dist/
```

## 7. بناء ملف APK لنظام Android
```bash
./gradlew :app:assembleDebug    # APK للتجربة
./gradlew :app:bundleRelease    # AAB للنشر على المتجر
```

## 8. اختبار التكامل بين هاتفين ولوحة التحكم
1. ثبّت التطبيق نفسه **SMS Sync** على الهاتف الأول والثاني.
2. سجّل الدخول على أحد الهاتفين (أو على لوحة الويب) بحساب المسؤول `tiktokamadou2000@gmail.com`.
3. سجّل الدخول على الهاتف الثاني بحساب Google آخر (`DEVICE_USER`).
4. على الهاتف الثاني: امنح أذونات `SMS` ثم فعّل مفتاح **مزامنة الرسائل الواردة** يدويًا.
5. عند وصول رسالة SMS (بالعربية أو الفرنسية أو الإنجليزية أو متعددة الأجزاء)، تُحفظ محليًا في Room وتُرفع عبر WorkManager مع منع التكرار ببصمة SHA-256، وتظهر فورًا في لوحة الإدارة.
6. يمكنك اختبار الوضع غير المتصل: افصل الإنترنت، استقبل SMS (ستظهر `PENDING`)، أعد الإنترنت وستُرفع تلقائيًا بالتوقيت الأصلي للاستقبال.
