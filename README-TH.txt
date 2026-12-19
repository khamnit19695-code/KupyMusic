Kupy Music 0.2.0 — Android starter project

สิ่งที่ต่อใช้งานในรุ่นนี้
- HTML/CSS/JavaScript UI ผ่าน WebView
- เลือกไฟล์ audio/video ด้วย Android OpenDocument
- เล่นไฟล์ด้วย AndroidX Media3 ExoPlayer
- PlaybackService ใช้ MediaSessionService เพื่อรองรับการเล่นต่อเมื่อออกจากหน้าแอป/ล็อกหน้าจอ
- MediaSession ให้ระบบ Android แสดงการควบคุมสื่อ/notification ระหว่างเล่น
- เปิด YouTube Music ทางการได้ แต่ยังไม่ได้ดึงสตรีมหรือรวมเสียงเข้ากับ player

ข้อจำกัดที่ยังเหลือ
- EQ 31 แบนด์และ Crossover ยังเป็น UI เท่านั้น ไม่ได้ประมวลผล DSP จริง
- การเล่นเบื้องหลังใช้กับไฟล์ที่เลือกใน player นี้ ไม่ได้รับประกันว่า YouTube Music จะส่งเสียงเข้า DSP
- YouTube Music ไม่มี public API สำหรับให้แอปทั่วไปดึงสตรีมเสียงดิบมาเล่นเอง
- รองรับชนิดไฟล์ตาม codec ที่ Android/อุปกรณ์รองรับ
- ต้องทดสอบ build บนอุปกรณ์/CI ก่อนถือว่าใช้งานได้จริง

Build
- JDK 17
- Android SDK Platform 35
- เปิดโปรเจกต์ใน Android Studio แล้ว Sync Gradle
- หรือใช้ GitHub Actions workflow ที่ .github/workflows/build.yml

สำคัญ: เป็น source project ไม่ใช่ APK ที่ผ่านการทดสอบแล้ว
