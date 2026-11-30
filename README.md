<div align="center">

# 🌿 Little Station
### Trạm Giám sát Môi trường, Lịch Âm Việt Nam & Cảnh báo Cháy Thời gian thực
*(ESP32-S3 Hardware · Java 21 · Spring Boot 3.5 · Server-Sent Events · Offline Dashboard)*

<p>
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 3.5" />
  <img src="https://img.shields.io/badge/ESP32--S3-Firmware-E7352C?style=for-the-badge&logo=espressif&logoColor=white" alt="ESP32-S3" />
  <img src="https://img.shields.io/badge/Realtime-SSE%20%2Fevents-0284C7?style=for-the-badge" alt="SSE Realtime" />
  <img src="https://img.shields.io/badge/Database-H2%20JDBC-004088?style=for-the-badge" alt="H2 Database" />
</p>

<p>
  <a href="#-trải-nghiệm-giao-diện-thực-tế">Giao diện thực tế</a> ·
  <a href="#-điểm-nổi-bật">Điểm nổi bật</a> ·
  <a href="#-kiến-trúc-hệ-thống">Kiến trúc</a> ·
  <a href="#-phần-cứng--sơ-đồ-đấu-nối">Sơ đồ đấu nối</a> ·
  <a href="#-chạy-nhanh-trong-1-phút">Chạy nhanh</a> ·
  <a href="#-rest-api--sse-endpoints">API Reference</a>
</p>

<img src="docs/images/hero-banner.jpg" alt="Little Station ESP32-S3 Hardware Showcase" width="100%" />

</div>

---

> **Little Station** biến một chiếc **ESP32-S3** nhỏ gọn trên bàn làm việc thành trạm môi trường thông minh: vừa đo nhiệt độ – độ ẩm trong phòng, hiển thị **Lịch Âm Việt Nam** & thời tiết **Open-Meteo** trên màn hình **LCD 16×2**, vừa canh chừng **cảnh báo cháy ưu tiên qua ngắt GPIO7** và đẩy tín hiệu tức thì lên **Dashboard Spring Boot** qua **Server-Sent Events (`/events`)**.

---

## 📸 Trải nghiệm Giao diện Thực tế

Dashboard nhúng sẵn bộ font cục bộ **Manrope**, tự chuyển **Sáng / Tối / Theo hệ thống**, chạy hoàn toàn **offline không cần CDN**.

### 1. Tổng quan Trạm — Chế độ Sáng & Chế độ Tối
Theo dõi nhiệt độ/độ ẩm cảm biến DHT11, thời tiết ngoài trời Open-Meteo, trạng thái Wi-Fi và xem trước màn hình **LCD 16×2 thời gian thực** (bấm **Next screen** để đổi mặt ngay từ trình duyệt).

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/dashboard-light-overview.jpg" alt="Little Station Light Dashboard" width="100%" />
      <br /><sub><b>Chế độ Sáng (Light Mode)</b> — Giao diện dịu mắt, xem trước LCD & Lịch Âm</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/images/dashboard-dark-overview.png" alt="Little Station Dark Dashboard" width="100%" />
      <br /><sub><b>Chế độ Tối (Dark Mode)</b> — Chạy trực tiếp trên Spring Boot <code>localhost:8080</code></sub>
    </td>
  </tr>
</table>

### 2. Biểu đồ Lịch sử 24 giờ (`Advanced PRO`) & Cảnh báo Cháy Ưu tiên 5 giây (SSE)
- **Biểu đồ xu hướng:** Lưu 1 mẫu/phút (tối đa **1.440 mẫu / 24h** trong H2 Database), chuyển nhanh khung `1h / 6h / 24h`, xem `Low / Avg / High` và tải ngay **CSV**.
- **Cảnh báo cháy tức thì:** Khi cảm biến lửa trên **GPIO7** kích hoạt, LCD bật đèn nền báo `FIRE DETECTED` đồng thời toàn bộ trình duyệt đang mở bật ngay cảnh báo ưu tiên 5 giây qua luồng **SSE `/events`**.

<table>
  <tr>
    <td width="56%" align="center">
      <img src="docs/images/dashboard-advanced-trends.png" alt="Little Station Environment Trends & CSV" width="100%" />
      <br /><sub><b>Tab Advanced PRO</b> — Biểu đồ nhiệt độ/độ ẩm, thống kê Min/Avg/Max & Export CSV</sub>
    </td>
    <td width="44%" align="center">
      <img src="docs/images/fire-alert-popup.jpg" alt="Priority 5-second Fire Alert Popup" width="100%" />
      <br /><sub><b>Priority Fire Alert (5s)</b> — Đẩy tức thì qua SSE, vượt qua chế độ Quiet Hours</sub>
    </td>
  </tr>
</table>

### 3. Cá nhân hóa 10 Mặt Hiển thị LCD 16×2 trên Di động & Desktop
<table>
  <tr>
    <td width="34%" align="center">
      <img src="docs/images/mobile-screen-picker.jpg" alt="Mobile LCD Screen Library Picker" width="260" />
    </td>
    <td width="66%" valign="top">
      <p>Chọn, sắp xếp thứ tự và bật/tắt tối đa <b>16 mục</b> trong danh sách phát từ <b>10 mẫu LCD 16×2</b> tích hợp sẵn (hỗ trợ tự xoay màn hình hoặc chạm nhẹ cảm biến Touch trên mạch để lật trang):</p>
      <pre><code>┌──────────────────┐   ┌──────────────────┐   ┌──────────────────┐
│ 08:30 18/11/26   │   │ IN: 27.6C  68%   │   │ FIRE DETECTED!   │
│ Am:10/10/2026    │   │ OUT: 22.7C Cloud │   │ Check area now   │
└──────────────────┘   └──────────────────┘   └──────────────────┘
  Lịch Âm Việt Nam       Môi trường + Thời tiết   Cảnh báo cháy 5s</code></pre>
      <ul>
        <li>🗓️ <b>Lịch Âm Việt Nam:</b> Chuyển đổi chính xác theo thuật toán <b>Hồ Ngọc Đức</b> (múi giờ <code>UTC+7</code>).</li>
        <li>🌤️ <b>Thời tiết ngoài trời:</b> Tự động cập nhật từ <b>Open-Meteo</b> (mặc định Quy Nhơn Nam: <code>13.7564°N, 109.2122°E</code>, lưu cache an toàn khi mất mạng).</li>
        <li>🌐 <b>Trang IP &amp; Quét Wi-Fi:</b> Hiển thị IP cục bộ / AP setup ngay trên LCD và quét Wi-Fi 2.4 GHz trực tiếp từ web.</li>
      </ul>
    </td>
  </tr>
</table>

---

## ✨ Điểm nổi bật

| Nhóm chức năng | Chi tiết kỹ thuật |
|---|---|
| 🔥 **Cảnh báo cháy ưu tiên** | Chốt ngắt phần cứng **GPIO7** (`active LOW` tùy chỉnh được cực tính), chống nhiễu/chống lặp `250 ms` rearm, phát SSE `/events` tối đa 3 client đồng thời (tự fallback polling), nút `Test 5-second alert` kiểm tra hiển thị độc lập. |
| 🌡️ **Cảnh báo môi trường** | Ngưỡng mặc định `> 35°C`, độ ẩm `< 30%` hoặc `> 80%`, giữ ngưỡng `30s`, trễ vòng *(hysteresis `1°C / 3% RH`)*, lưu 32 sự kiện gần nhất và hỗ trợ **Giờ yên tĩnh qua nửa đêm** *(Quiet Hours)*. |
| ☕ **Backend Spring Boot chuẩn** | Kiến trúc phân tầng rõ ràng (`config`, `controller`, `dto`, `exception`, `model`, `repository`, `service`), H2 file DB (`./data/littlestation`), kiểm soát ghi đè cấu hình bằng `revision` và sao lưu JSON sạch (ẩn mật khẩu Wi-Fi). |
| 📡 **Sẵn sàng kết nối phần cứng thật** | Node ESP32-S3 đẩy dữ liệu trực tiếp vào `POST /api/telemetry`; có sẵn chế độ **mô phỏng cảm biến** (`simulation-enabled: true`) để trải nghiệm trọn vẹn mà không cần cắm mạch. |
| 🎨 **Web Offline hoàn chỉnh** | Nhúng sẵn font **Manrope 400/500/600/700**, tương thích desktop & mobile, hoạt động mượt cả trong mạng nội bộ không có Internet. |

---

## 🏗️ Kiến trúc Hệ thống

```mermaid
flowchart LR
    subgraph Hardware ["🔌 Phần cứng ESP32-S3"]
        DHT["DHT11 (GPIO4)"]
        FLAME["Flame Digital (GPIO7)"]
        TOUCH["Touch Pad (GPIO6)"]
        LCD["LCD 16×2 I2C (GPIO8/9)"]
        ESP["ESP32-S3 Firmware"]
        DHT --> ESP
        FLAME -- "Interrupt" --> ESP
        TOUCH --> ESP
        ESP --> LCD
    end

    subgraph Backend ["☕ Spring Boot 3.5 Server (Java 21)"]
        API["REST & SSE Controllers"]
        SVC["Services (Station · AlertEngine · Flame · Lunar · Weather · LcdRender)"]
        H2[("H2 SQL DB\nstation_config\nhistory_samples\nalert_events")]
        API --> SVC --> H2
    end

    METEO["🌤️ Open-Meteo API"] --> SVC
    ESP -- "POST /api/telemetry" --> API
    API -- "SSE /events & JSON" --> UI["💻 Offline Web Dashboard"]
```

---

## 🔌 Phần cứng & Sơ đồ Đấu nối

<div align="center">
  <img src="docs/images/wiring-diagram.jpg" alt="Little Station ESP32-S3 Wiring Schematic" width="92%" />
</div>

> ⚠️ **Lưu ý an toàn:** Ngắt hoàn toàn nguồn USB và nguồn ngoài trước khi đấu dây. Tất cả chân `GND` phải nối chung. Không đưa tín hiệu `5V` trực tiếp vào GPIO của ESP32-S3 (mạch LCD 5V cần bộ chuyển mức I2C). Module cảm biến lửa hồng ngoại phục vụ học tập/thử nghiệm, **không thay thế thiết bị báo cháy/khói đạt chuẩn an toàn**.

| Module | Chân tín hiệu | ESP32-S3 GPIO | Nguồn | Ghi chú |
|---|---|---|---|---|
| **LCD 16×2 I2C** | `SDA` / `SCL` | `GPIO 8` / `GPIO 9` | `3.3V` | Dùng level shifter nếu LCD chạy 5V |
| **DHT11** | `DATA` / `OUT` | `GPIO 4` | `3.3V` | Đọc nhiệt độ & độ ẩm trong nhà |
| **Touch Sensor** | `SIG` | `GPIO 6` | `3.3V` | Chạm đổi màn hình · Giữ 5s vào AP setup |
| **Digital Flame** | `DO` / `DOUT` | `GPIO 7` | `3.3V` | Để trống `AO` · Active `LOW` mặc định |

---

## 🚀 Chạy nhanh trong 1 phút

### 1. Chạy Backend Spring Boot & Dashboard (không cần cắm phần cứng)
**Yêu cầu:** JDK 21+ & Apache Maven 3.9+

```powershell
mvn spring-boot:run
```

- 🌐 **Dashboard:** [http://localhost:8080/](http://localhost:8080/)
- 🗄️ **H2 Console:** [http://localhost:8080/h2-console](http://localhost:8080/h2-console) *(JDBC URL: `jdbc:h2:file:./data/littlestation`, User: `sa`, Password để trống)*

### 2. Thử đẩy dữ liệu cảm biến hoặc giả lập cháy ngay từ PowerShell
```powershell
# Đẩy 1 gói telemetry như từ ESP32-S3 thật
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/telemetry" `
  -ContentType "application/json" `
  -Body '{"tempC": 36.4, "humPct": 58.0, "flameTriggered": false}'

# Kích hoạt thử cảnh báo cháy 5 giây (bật popup thời gian thực qua SSE)
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/action" `
  -ContentType "application/json" `
  -Body '{"action": "test-fire"}'
```

### 3. Nạp Firmware lên ESP32-S3 (tùy chọn)
1. Nếu chỉnh sửa giao diện web nhúng trong `web/`, đóng gói lại tài nguyên:
   ```powershell
   python scripts/package_portal.py
   ```
2. Mở `environment_test/environment_test.ino` trên **Arduino IDE**:
   - **Board:** `ESP32S3 Dev Module` *(Core `esp32 3.3.12`)* · **USB Mode:** `Hardware CDC and JTAG` · **USB CDC On Boot:** `Enabled`
   - **Thư viện:** `DHT sensor library 1.4.7`, `Adafruit Unified Sensor 1.1.15`, `LiquidCrystal I2C 1.1.2`, `ArduinoJson 7.4.3`
3. Giữ cảm biến chạm **5 giây** để bật Wi-Fi cấu hình `IOT-CALENDAR` *(mật khẩu: `lichviet123`)* và truy cập `http://192.168.4.1/`.

---

## 📡 REST API & SSE Endpoints

| Method | Endpoint | Chức năng |
|---|---|---|
| `GET` | `/api/state` | Toàn bộ trạng thái trạm (DHT11, thời tiết, Lịch Âm, nội dung 2 dòng LCD, trạng thái cháy) |
| `POST` | `/api/action` | Điều khiển từ xa: `next`, `show` (chọn mặt LCD), `test-fire` (thử báo cháy 5s) |
| `POST` | `/api/telemetry` | Tiếp nhận telemetry thực tế từ node ESP32-S3 |
| `GET` / `POST` | `/api/config` | Đọc và lưu cấu hình đầy đủ (có kiểm tra `revision` chống ghi đè xung đột) |
| `GET` | `/api/backup` | Tải tệp sao lưu cấu hình JSON *(tự động loại trừ mật khẩu Wi-Fi)* |
| `GET` | `/api/history?minutes=60\|360\|1440` | Dữ liệu biểu đồ lịch sử 1h / 6h / 24h |
| `GET` | `/api/history.csv` | Xuất toàn bộ lịch sử đo sang file CSV (UTF-8) |
| `GET` | `/api/alerts` | 32 sự kiện cảnh báo môi trường gần nhất |
| `GET` | `/api/fire` | Trạng thái tức thời cảm biến lửa |
| `GET` | `/events` | Luồng **Server-Sent Events (`text/event-stream`)** đẩy cảnh báo cháy thời gian thực |
| `POST` | `/api/wifi` | Lưu thông tin Wi-Fi mới *(không trả về hoặc ghi log mật khẩu)* |
| `POST` / `GET` | `/api/wifi/scan` | Quét và lấy danh sách mạng Wi-Fi 2.4 GHz (SSID, RSSI, trạng thái bảo mật) |

---

## 📂 Cấu trúc Mã nguồn

<details>
<summary><b>Nhấn để mở rộng toàn bộ cây thư mục dự án</b></summary>

```text
iot/
├── pom.xml                                       # Maven (Java 21, Spring Boot 3.5.16)
├── docs/images/                                  # Ảnh minh họa phần cứng, sơ đồ đấu nối & giao diện
├── src/
│   ├── main/
│   │   ├── java/vn/qnu/littlestation/
│   │   │   ├── LittleStationApplication.java
│   │   │   ├── config/                           # StationProperties, WebConfig
│   │   │   ├── controller/                       # Station, Config, History, Alert, FlameEvent (SSE), Wifi
│   │   │   ├── dto/                              # ActionRequest, TelemetryIngestRequest, WifiConnectRequest, ApiErrorResponse
│   │   │   ├── exception/                        # ApiException, GlobalExceptionHandler
│   │   │   ├── model/                            # DeviceConfig, ScreenKind, LunarDate, HistorySample, AlertEvent, FireSnapshot, WeatherData
│   │   │   ├── repository/                       # ConfigRepository, HistoryRepository, AlertRepository (Spring JDBC)
│   │   │   └── service/                          # Station, Config, Weather, LunarCalendar, AlertEngine, History, FlameAlert, LcdRender, Wifi, Scheduler
│   │   └── resources/
│   │       ├── application.yml                   # Cấu hình port 8080, H2 DB & thông số trạm
│   │       ├── schema.sql                        # Tạo bảng station_config, history_samples, alert_events
│   │       └── static/                           # Offline Manrope dashboard (index.html, css/, js/, fonts/)
│   └── test/
│       └── java/vn/qnu/littlestation/
│           ├── AlertEngineServiceTest.java       # Unit test ngưỡng & hysteresis cảnh báo môi trường
│           ├── FlameAlertServiceTest.java        # Unit test cảnh báo cháy & rearm 250ms
│           ├── LunarCalendarServiceTest.java     # Unit test chuyển đổi Lịch Âm Việt Nam
│           └── StationApiIntegrationTest.java    # Integration test REST API & telemetry
├── environment_test/                             # Firmware Arduino ESP32-S3 (.ino & các module .h)
├── web/                                          # Mã nguồn giao diện nhúng cho firmware ESP32-S3
└── scripts/                                      # package_portal.py & script kiểm thử thiết bị
```

</details>

---

## 🧪 Kiểm thử & Đóng gói

Chạy toàn bộ **6 unit & integration tests** (`AlertEngineServiceTest`, `FlameAlertServiceTest`, `LunarCalendarServiceTest`, `StationApiIntegrationTest`) và đóng gói file chạy JAR:

```powershell
mvn test package
java -jar target/little-station-1.0.0.jar
```

---

## 🔗 Nguồn tham khảo & Tác giả

- **Dữ liệu thời tiết:** [Open-Meteo API](https://open-meteo.com/en/docs)
- **Thuật toán Lịch Âm Việt Nam:** Dựa theo Hồ Ngọc Đức ([amlich-aa98.js](https://github.com/vanng822/amlich/blob/master/lib/amlich-aa98.js)) — giữ nguyên ghi nhận bản quyền gốc trong mã nguồn.

**Nguyễn Thành Toàn** — Sinh viên Công nghệ Phần mềm (CNTT K46A), Trường Đại học Quy Nhơn (QNU)  
📧 `toannguyen.260905@gmail.com` · 🐙 [github.com/toannguyen260905](https://github.com/toannguyen260905)
