# kupy music — Android 31-Band System EQ

แอปอีควอไลเซอร์ **31 แบนด์ (1/3 Octave, 20 Hz – 20 kHz)** สำหรับ **Android 9 (API 28) ขึ้นไป** เขียนด้วย Kotlin + Jetpack Compose + `DynamicsProcessing` API

## ฟีเจอร์
- **31-Band Post-EQ** มาตรฐาน ISO (`20 Hz` – `20 kHz`) แตะค้าง/แตะสองครั้งที่แถบเพื่อรีเซ็ต `0 dB`
- **ปุ่มข้ามย่านความถี่** (`ต่ำ 20–160` / `กลาง 200–2k` / `แหลม 2.5k–20k`)
- **Preamp (-12 ถึง +12 dB)**, **Bass Boost (0–100%)** และ **Limiter กันเสียงแตก**
- **Preset สำเร็จรูป 9 แบบ** (Flat, Bass Boost, Pop, Rock, Jazz, Vocal, Electronic, Acoustic, Classical) + **บันทึก Preset เอง**
- **กราฟเส้น EQ Curve แบบเรียลไทม์**
- **รองรับ 2 โหมดเสียง:**
  - `Global Mix (0)` — พยายามจับเสียงรวมของระบบ
  - **Auto Session Broadcast** — รับ `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` จากแอปเพลง (เช่น Spotify หรือแอปเล่นเพลงที่เปิดส่ง session) ผ่าน `SessionReceiver`
- **Foreground Service (`KupyEqService`)** ช่วยให้ EQ ทำงานต่อในพื้นหลังพร้อมปุ่มปิดในแจ้งเตือน

## วิธีเปิดและสร้างไฟล์ APK
1. เปิดโฟลเดอร์ `kupy-music-eq` ด้วย **Android Studio (Ladybug 2024.2 ขึ้นไป)**
2. รอ Gradle Sync ดาวน์โหลด dependency ให้เสร็จ
3. เสียบมือถือ Android (เปิด USB Debugging) แล้วกด **Run** หรือเลือก **Build > Build Bundle(s) / APK(s) > Build APK(s)**

## ข้อจำกัดสำคัญของ Android ที่ควรรู้
- บางยี่ห้อมือถือและบางแอป (เช่น YouTube Music บางเวอร์ชัน) อาจไม่ส่ง `AudioEffect` session ID หรือจำกัดการใช้ `sessionId = 0` บน Android รุ่นใหม่ หากปรับ `Global Mix (0)` แล้วเสียงไม่เปลี่ยน ให้ลองเปิดแอปเพลงนั้นแล้วดูว่าชื่อแอปขึ้นมาเป็นชิป Session ด้านบนหรือไม่ครับ
