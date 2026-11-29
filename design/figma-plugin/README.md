# ScamSense – Figma plugin (สร้างดีไซน์ทั้งแอป)

ปลั๊กอินนี้สร้างดีไซน์ของแอป ScamSense ทั้งหมดลงในไฟล์ Figma ที่เปิดอยู่ ใช้เวลาประมาณ 10–30 วินาที

- 📱 **App screens** – 17 หน้าจอ (411×891 dp) พร้อม prototype 50+ interaction และ 4 flow
- 🧩 **Components** – ไอคอน 47 ตัว, โลโก้, Button, ListRow, TabBar, Chip, Switch, Gauge ฯลฯ
  (Switch / Chip / ChoiceTile กดสลับได้ใน Present)
- 🎨 **Foundations** – สี (Variables) และตัวอักษร (Text styles) ฟอนต์ IBM Plex Sans Thai

## วิธีใช้ (ต้องใช้ Figma แอปบนคอมพิวเตอร์)

1. แตกไฟล์ zip
2. เปิด **Figma Desktop** แล้วสร้างไฟล์ Design ใหม่ที่ว่าง (New design file)
3. เมนู ☰ → **Plugins → Development → Import plugin from manifest…**
   แล้วเลือกไฟล์ `manifest.json` ในโฟลเดอร์ที่แตกออกมา
4. เมนู ☰ → **Plugins → Development → ScamSense – App design**
5. รอจนขึ้นข้อความ "สร้างเสร็จแล้ว" แล้วกด **▶ Present** และเลือก flow ที่มุมซ้าย

หมายเหตุ
- ใช้ไฟล์ใหม่ที่ว่างทุกครั้ง ถ้าไฟล์มีดีไซน์ ScamSense อยู่แล้ว ปลั๊กอินจะไม่สร้างซ้ำ
- แพลน Starter ของ Figma มีได้ไฟล์ละ 3 หน้า ถ้าสร้างหน้าเพิ่มไม่ได้ ปลั๊กอินจะวางทุกอย่างในหน้าเดียว
- ไอคอนมาจาก Material Design Icons (Apache License 2.0)
