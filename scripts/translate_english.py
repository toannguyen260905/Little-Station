"""One-time source migration of the station UI, API messages and built-in LCD labels."""
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
PAIRS=r'''
% mưa là xác suất có mưa theo giờ. Dấu * trên LCD cho biết dữ liệu cũ hoặc lần tải gần nhất có lỗi.	Rain % is the hourly chance of rain. An asterisk on the LCD means cached data or a failed update.
Chưa kết nối được với trạm. Hãy kiểm tra Wi-Fi và địa chỉ IP. Dữ liệu cũ được giữ lại để bạn đối chiếu.	Cannot reach the station. Check your Wi-Fi and IP address. Last known readings remain visible for reference.
Danh sách mặt, địa điểm và Wi-Fi được lưu trên ESP32. Đồng hồ cần Internet để lấy lại giờ sau khi mất điện.	Screens, location and Wi-Fi are saved on the ESP32. Internet is needed to restore the clock after a power loss.
Đổi mạng có thể làm địa chỉ IP thay đổi. Nếu cần, giữ chạm 5 giây rồi kết nối IOT-CALENDAR và mở 192.168.4.1.	Changing networks may change the IP. Hold touch for 5 seconds, join IOT-CALENDAR and open 192.168.4.1 if needed.
Dự báo được lấy theo tọa độ đại diện, không phải vị trí GPS của trạm. Số đo trong phòng vẫn đến từ DHT11.	Forecasts use representative coordinates, not device GPS. Indoor readings still come from the DHT11.
Mật khẩu cần ít nhất 8 ký tự, hoặc để trống nếu mạng mở.	Use at least 8 password characters, or leave blank for an open network.
Chọn mẫu có sẵn rồi tùy chỉnh theo ý bạn. Hình xem trước dùng số minh họa.	Choose a ready-made template and make it yours. Template previews use example readings.
Chọn mặt có sẵn, sắp xếp thứ tự và để mỗi lần chạm mở ra đúng thông tin bạn cần.	Choose your screens, arrange their order and bring the right information into view with each tap.
Chọn nơi lấy thời tiết và giữ dự báo luôn được cập nhật.	Choose a weather location and keep your forecast up to date.
Một lần chạm chuyển sang mặt kế tiếp trong danh sách.	Each tap moves to the next enabled screen in this list.
Giờ, ngày dương và lịch âm trong một góc nhìn.	Time, date and the Vietnamese lunar calendar at a glance.
Một mặt tối giản với giờ chạy đến từng giây.	A minimal clock that updates every second.
Nhiệt độ ngoài trời, độ ẩm và biểu tượng thời tiết.	Outdoor temperature, humidity and a weather icon.
Chọn một trong 6 giờ tới, có xác suất mưa.	Choose one of the next six hours, including rain probability.
Nhiệt độ và độ ẩm đo trực tiếp từ DHT11.	Temperature and humidity measured by the DHT11.
Wi-Fi, cảm biến và thời gian trạm hoạt động.	Wi-Fi, sensor status and station uptime.
Hai dòng chữ không dấu, tối đa 16 ký tự mỗi dòng.	Two lines of plain text, up to 16 ASCII characters per line.
Nhiệt độ và độ ẩm thấp nhất, cao nhất kể từ lúc bật trạm.	Lowest and highest temperature and humidity since startup.
Ngưỡng đang được theo dõi và cảnh báo môi trường đang có.	Monitor configured limits and active environmental alerts.
Mỗi phút lưu một mẫu, tối đa 24 giờ. Lịch sử nằm trong RAM và bắt đầu lại khi trạm khởi động lại. Di chuột, chạm hoặc dùng phím mũi tên trên biểu đồ để xem số đo.	One sample per minute, up to 24 hours. History is held in RAM and resets on restart. Hover, tap or use arrow keys to inspect readings.
Cảnh báo hiện trên giao diện và nhắc trên LCD 5 giây. Có khoảng hồi phục 1°C / 3% độ ẩm để tránh báo lặp khi số đo dao động.	Alerts appear here and on the LCD for 5 seconds. Recovery uses a 1°C / 3% humidity margin to avoid repeated alerts near a threshold.
Đây là cảnh báo tại trạm và trên trang đang mở, chưa phải thông báo đẩy khi bạn ở xa. Lỗi cảm biến cũng được theo dõi.	Alerts appear on this station and its open dashboard. Remote push notifications are not configured. Sensor faults are monitored too.
Trong khung giờ này, chạm sẽ bật đèn tạm thời 30 giây. Màn hình vẫn đọc cảm biến và cập nhật dữ liệu khi đèn tắt.	During quiet hours, a tap wakes the backlight for 30 seconds. Sensors and updates keep running while the light is off.
Cần đồng bộ giờ. Công tắc đèn nền trong mục Thiết bị vẫn là thiết lập chính.	Requires a synchronized clock. The main backlight switch in Device settings still applies.
Chỉ ghi khi trạng thái thay đổi, tối đa 32 sự kiện gần nhất. Nhật ký bắt đầu lại sau khi khởi động trạm.	Only state changes are recorded, up to 32 recent events. The log resets on restart.
Bản sao gồm các mặt hiển thị, thời tiết, cảnh báo và lịch đêm; không kèm mật khẩu Wi-Fi. Sau khi nhập, xem lại rồi bấm Lưu thay đổi để áp dụng.	Backups include screens, weather, alerts and quiet hours, but no Wi-Fi password. Review an imported backup, then choose Save changes to apply it.
Chưa có sự kiện. Nhật ký được ghi khi trạng thái cảnh báo thay đổi.	No events yet. Changes in alert state will appear here.
Chưa có số đo hợp lệ trong khoảng này.	No valid readings in this time range yet.
Đã có mẫu đầu tiên. Biểu đồ sẽ nối khi có mẫu tiếp theo.	First sample recorded. A trend line will appear as more samples arrive.
Đã nhập vào bản chỉnh sửa. Xem lại rồi Lưu thay đổi để áp dụng.	Backup loaded into your draft. Review it, then save to apply.
Đã thêm vào bản chỉnh sửa. Lưu để áp dụng.	Added to your draft. Save changes to apply.
Đã lưu trên trạm và áp dụng lên LCD.	Saved on the station and applied to the LCD.
Đã chọn điểm đại diện Quy Nhơn Nam. Lưu để áp dụng.	Quy Nhon Nam selected. Save changes to apply.
Đã lưu Wi-Fi. Trạm đang kết nối; IP có thể thay đổi.	Wi-Fi saved. The station is connecting; its IP may change.
Đã hoàn tác thay đổi chưa lưu.	Unsaved changes discarded.
Đã chuyển mặt trên LCD.	LCD screen changed.
Không phải bản sao cấu hình của trạm.	This is not a valid station configuration backup.
Không thực hiện được thao tác.	The action could not be completed.
Tệp cấu hình quá lớn.	The backup file is too large.
Chưa tải được lịch sử: 	Could not load history: 
Không nhập được: 	Import failed: 
Độ tương phản chữ được chỉnh bằng biến trở phía sau LCD.	Adjust text contrast using the potentiometer on the back of the LCD.
Thiết lập theo bạn, kể cả khi tắt nguồn.	Your settings stay with the station.
Thiết lập luôn có bản sao	Keep a copy of your setup
Mang cấu hình của bạn sang một ngày khác.	A familiar setup, ready whenever you need it.
Hiểu trạm của bạn hơn	Know your station better
Theo dõi xu hướng, đặt cảnh báo và giữ lại thiết lập của bạn.	Explore trends, set alerts and keep a copy of your setup.
Nhịp môi trường	Environment trends
Đang lấy lịch sử từ trạm…	Loading station history…
Khoảng lịch sử	History range
Nhiệt độ cao từ (°C)	High temperature threshold (°C)
Độ ẩm thấp từ (%)	Low humidity threshold (%)
Độ ẩm cao từ (%)	High humidity threshold (%)
Thời gian duy trì vượt ngưỡng (giây)	Threshold hold time (seconds)
Bật cảnh báo môi trường	Enable environmental alerts
Cảnh báo môi trường	Environmental alerts
Chỉ báo khi vượt ngưỡng đủ lâu.	Trigger only after a sustained threshold exceedance.
Nhẹ nhàng về đêm	Quieter nights
Để đèn nền nghỉ theo giờ Việt Nam.	Rest the backlight on a Vietnam-time schedule.
Bật chế độ đêm	Enable quiet hours
Tắt đèn từ	Lights off at
Bật lại lúc	Lights on at
Chế độ hiện tại	Current mode
Đèn nền thực tế	Actual backlight
Nhật ký cảnh báo	Alert history
Đang lấy nhật ký…	Loading events…
Đang lấy số đo…	Loading readings…
Sao lưu JSON	Back up JSON
Nhập bản sao	Import backup
Từ lúc bật trạm	Since startup
Đang chờ cảm biến.	Waiting for sensor readings.
Xuất CSV	Export CSV
Đã tắt cảnh báo theo cấu hình	Alerts disabled in settings
Đã kết thúc cảnh báo	Alert cleared
Đang vượt ngưỡng	Above threshold
Chưa có cảnh báo	No active alerts
Đang có cảnh báo	Active alerts
Ngoài giờ đêm	Outside quiet hours
Đang trong giờ đêm	Quiet hours active
Sáng tạm · còn 	Awake for 
Chưa bật	Disabled
Đang sáng	On
Đang tắt	Off
Đã tắt	Disabled
Hồi phục	Recovered
Chạm để xem một thời điểm.	Tap to inspect a reading.
Biểu đồ 	Chart: 
. Dùng phím mũi tên để xem số đo.	. Use arrow keys to inspect readings.
Sau bật 	Uptime: 
Không đọc được cảm biến	Sensor reading unavailable
Nhiệt độ cao	High temperature
Độ ẩm thấp	Low humidity
Độ ẩm cao	High humidity
Lỗi cảm biến	Sensor fault
Trạm nhỏ · Cấu hình	Little Station · Settings
Trạm nhỏ của mình	My environment station
Quy Nhơn Nam, Gia Lai	Quy Nhon Nam, Gia Lai
Quy Nhơn Nam	Quy Nhon Nam
trạm nhỏ	little station
Không gian của bạn	Your space
Tổng quan	Overview
Mặt hiển thị	Screens
Thời tiết hiện tại	Current weather
Thời tiết	Weather
Thiết bị	Device
Nâng cao	Advanced
Kết nối trong mạng nhà	Connected locally
Thiết lập được lưu trên trạm.	Settings are saved on your station.
Trạm môi trường	Environment station
Chuyển giao diện sáng tối	Toggle light and dark theme
Chuyển sáng / tối	Toggle light / dark
Điều hướng chính	Main navigation
Điều hướng trên điện thoại	Mobile navigation
Mọi thứ đang diễn ra	Your station at a glance
Đang lấy trạng thái từ thiết bị…	Loading station status…
Một chạm, một góc nhìn.	A fresh view with every tap.
Nội dung LCD hiện tại	Current LCD content
Đang hiển thị	On the LCD
Chờ thiết bị	Waiting for station
Chuyển LCD sang mặt tiếp theo	Show the next LCD screen
Mặt tiếp	Next screen
Nhiệt độ phòng	Indoor temperature
Độ ẩm phòng	Indoor humidity
Đo tại cảm biến DHT11	Measured by DHT11
Chưa nhận số đo	No readings yet
Ngoài trời	Outdoors
Đang chờ dữ liệu thời tiết	Waiting for weather data
Nhịp hoạt động	Station activity
Kết nối Wi-Fi	Wi-Fi connection
Địa chỉ truy cập	Access address
Thời gian hoạt động	Uptime
Đồng bộ ngày giờ	Clock sync
Đang kiểm tra	Checking
Màn hình theo cách của bạn	Your screen, your way
Thêm những điều bạn muốn nhìn thấy.	Make room for the things that matter to you.
Sắp xếp mặt hiển thị	Arrange your screens
Chọn điều muốn thấy	Choose your view
Thêm mặt này	Add this screen
Thêm mặt	Add screen
Tự chuyển mặt	Auto-rotate screens
Tắt · chuyển bằng chạm	Off · tap to switch
Trở về mặt đầu khi không chạm	Return home when idle
Giữ mặt đang xem	Keep the current screen
Sau 30 giây	After 30 seconds
Sau 1 phút	After 1 minute
Sau 2 phút	After 2 minutes
Sau 5 phút	After 5 minutes
Đang tải mặt hiển thị…	Loading screens…
Tối đa 16 mặt. Cần bật ít nhất một mặt.	Up to 16 screens. Keep at least one enabled.
Khám phá thư viện	Explore templates
Nhìn ra ngoài cửa sổ	A look outside
Địa điểm theo dõi	Weather location
Tên địa điểm	Location name
Ví dụ: Quy Nhơn Nam, Gia Lai	Example: Quy Nhon Nam, Gia Lai
Tên để nhận diện địa điểm trong giao diện.	A friendly name for this location.
Vĩ độ	Latitude
Kinh độ	Longitude
Cập nhật thời tiết	Weather refresh interval
Dùng điểm Quy Nhơn Nam	Use Quy Nhon Nam
Các giờ sắp tới	The hours ahead
Chờ dữ liệu từ trạm	Waiting for station data
Dự báo sẽ xuất hiện sau khi trạm có Internet.	Forecasts will appear when the station is online.
Chưa có thời điểm cập nhật.	No update received yet.
Một chút thiết lập	Make it yours
Kết nối, cá nhân hóa và kiểm tra trạm của bạn.	Connect, personalize and check your station.
Thông tin & màn hình	Identity & display
Tên thiết bị	Device name
Giao diện trên trình duyệt này	Theme on this browser
Theo hệ thống	System
Sáng	Light
Tối	Dark
Đèn nền LCD	LCD backlight
Bật hoặc tắt đèn nền của màn hình.	Switch the LCD backlight on or off.
Bật đèn nền LCD	Enable LCD backlight
Đang kiểm tra kết nối	Checking connection
Tên Wi-Fi mới	New Wi-Fi name
Tên mạng Wi-Fi 2,4 GHz	2.4 GHz Wi-Fi network name
Mật khẩu	Password
Để trống nếu mạng không có mật khẩu	Leave blank for an open network
Lưu và kết nối Wi-Fi	Save and connect Wi-Fi
Tình trạng trạm	Station health
Phần cứng	Hardware
Màn hình	Display
Cảm biến	Sensor
Tín hiệu Wi-Fi	Wi-Fi signal
Bộ nhớ còn trống	Free memory
Địa chỉ trong mạng nhà	Local IP address
Mạng cấu hình	Setup network
Một mặt mới cho trạm.	A new face for your station.
Đóng thư viện	Close template library
Có thay đổi chưa lưu	Unsaved changes
Lưu để áp dụng lên màn hình và thiết bị.	Save to apply changes to the LCD and station.
Hoàn tác	Discard
Lưu thay đổi	Save changes
Lịch Việt Nam	Vietnamese calendar
Đồng hồ có giây	Clock with seconds
Dự báo theo giờ	Hourly forecast
Môi trường trong phòng	Indoor environment
Trạng thái thiết bị	Device status
Lời nhắn của bạn	Your message
Thống kê min / max	Sensor min / max
Trạng thái cảnh báo	Alert status
Tên mặt	Screen name
Mốc dự báo	Forecast offset
Giờ tiếp theo thứ 	Upcoming hour 
Dòng 1 · không dấu	Line 1 · plain text
Dòng 2 · không dấu	Line 2 · plain text
Bật mặt 	Enable screen: 
Hiện trên LCD	Show on LCD
Hiện 	Show 
 trên LCD	 on LCD
Chỉnh sửa mặt 	Edit screen 
Chỉnh sửa	Edit
Đưa mặt 	Move screen 
 lên trên	 up
 xuống dưới	 down
Lên trên	Move up
Xuống dưới	Move down
Bỏ mặt 	Remove screen 
 khỏi danh sách	 from playlist
Bỏ khỏi danh sách	Remove from playlist
Trạm hỗ trợ tối đa 16 mặt.	The station supports up to 16 screens.
Cần bật ít nhất một mặt hiển thị.	Enable at least one screen.
Chưa tải được cấu hình.	Could not load settings.
Thử lại	Retry
Chưa kết nối Wi-Fi	Wi-Fi disconnected
Chưa kết nối mạng nhà	Not connected to home Wi-Fi
Chưa kết nối	Disconnected
Đã kết nối	Connected
Đang kết nối…	Connecting…
Đang kết nối	Connecting
Chưa nhận LCD	LCD unavailable
Chưa có mặt	No screen selected
Cảm biến đang hoạt động	Sensor is online
Chưa đọc được cảm biến	Sensor reading unavailable
DHT11 · Chưa có số đo	DHT11 · No readings
DHT11 · Hoạt động	DHT11 · Online
Giờ Việt Nam · Đã đồng bộ	Vietnam time · Synced
Đang chờ Internet	Waiting for Internet
Đang nối: 	Connected to: 
Đang tải danh sách mặt…	Loading screen list…
Đang tải dữ liệu	Loading data
Cần kết nối Internet	Internet required
Chưa có	Unavailable
Đang lưu…	Saving…
Dữ liệu lúc 	Updated at 
Nắng	Sunny
Trời quang	Clear
Có mây	Cloudy
Sương mù	Fog
Mưa dông	Thunderstorm
Tuyết	Snow
Có mưa	Rain
Nhiệt độ	Temperature
Độ ẩm	Humidity
nhiệt độ	temperature
độ ẩm	humidity
Nhiệt:	Temp:
Ẩm:	RH:
Thấp 	Low 
Cao 	High 
 mẫu trong khoảng chọn · 	 samples in range · 
 mẫu đang lưu	 samples stored
 mặt đang bật · Thiết lập được lưu trên trạm	 enabled screens · Settings saved on the station
 mặt · 	 screens · 
 đang bật. Cần bật ít nhất một mặt.	 enabled. Keep at least one screen enabled.
 · Cập nhật trực tiếp từ thiết bị	 · Live from your station
 · Dữ liệu cũ	 · Cached data
 · Giờ +	 · Hour +
 · Tự cập nhật mỗi 	 · Refreshes every 
 · Đang chờ cập nhật mới	 · Waiting for an update
 mưa	 rain
 giờ 	 hours 
 ngày 	 days 
 phút	 min
 giây	 seconds
1 giờ	1 hour
6 giờ	6 hours
24 giờ	24 hours
Mỗi 15 phút · đề xuất	Every 15 minutes · recommended
Mỗi 5 giây	Every 5 seconds
Mỗi 10 giây	Every 10 seconds
Mỗi 15 giây	Every 15 seconds
Mỗi 30 giây	Every 30 seconds
Mỗi 60 giây	Every 60 seconds
Mỗi 10 phút	Every 10 minutes
Mỗi 30 phút	Every 30 minutes
Mỗi 60 phút	Every 60 minutes
Tên thiết bị hoặc địa điểm trống / quá dài.	Device or location name is empty or too long.
Tọa độ phải là số.	Coordinates must be numeric.
Tọa độ không hợp lệ.	Invalid coordinates.
Chu kỳ cập nhật hoặc hiển thị không hợp lệ.	Invalid refresh or display interval.
Cấu hình nâng cao không hợp lệ.	Invalid advanced settings.
Kiểm tra ngưỡng cảnh báo, thời gian chờ (3–600 giây) và khung giờ đêm.	Check alert limits, hold time (3–600 seconds) and quiet hours.
Cần từ 1 đến 16 mặt hiển thị.	Use between 1 and 16 screens.
Mặt hiển thị không hợp lệ. Lời nhắn LCD tối đa 16 ký tự không dấu mỗi dòng.	Invalid screen. LCD messages allow 16 ASCII characters per line.
Cấu hình đã thay đổi ở nơi khác. Tải lại trang trước khi lưu.	Settings changed elsewhere. Reload before saving.
Chưa lưu được vào bộ nhớ trạm. Vui lòng thử lại.	Could not save to station memory. Please retry.
Không lưu được Wi-Fi.	Could not save Wi-Fi settings.
Mặt hiển thị không tồn tại hoặc đang tắt.	The requested screen is missing or disabled.
Nội dung quá dài.	Request is too large.
Dữ liệu gửi lên không hợp lệ.	Invalid request data.
Trạm đang bận. Vui lòng thử lại.	The station is busy. Please retry.
Chưa nhận được xác nhận. Tải lại cấu hình trước khi thử lưu lại.	No confirmation received. Reload settings before retrying.
Chưa đủ bộ nhớ để đọc lịch sử. Vui lòng thử lại.	Not enough memory to read history. Please retry.
Chưa đủ bộ nhớ để xuất dữ liệu.	Not enough memory to export data.
Kiểm tra tên Wi-Fi và mật khẩu (8–63 ký tự hoặc để trống).	Check Wi-Fi name and password (8–63 characters, or blank).
Thao tác không hợp lệ.	Invalid action.
Không tìm thấy trang này.	Page not found.
Canh bao: TAT	Alerts: OFF
Cai trong web	Set up on web
! CANH BAO	! ALERT
Loi cam bien	Sensor error
Nhiet do cao	High temperature
Do am cao	High humidity
Do am thap	Low humidity
Chua co canh bao	No active alerts
Dang theo doi...	Monitoring...
Thoi tiet ngoai	Outdoor weather
Cho WiFi...	Waiting for WiFi
Cho dong bo gio	Waiting for time
Dang tai tiet...	Loading weather
Ngoai: 	Outdoor: 
 Am:%d%%	 RH:%d%%
 Mua:%s	 Rain:%s
Du bao da cu	Forecast expired
Cho cap nhat...	Waiting for data
Dang lay gio...	Syncing time...
Cho Internet/NTP	Waiting for NTP
Thu Hai	Mon
Thu Ba	Tue
Thu Tu	Wed
Thu Nam	Thu
Thu Sau	Fri
Thu Bay	Sat
"CN"	"Sun"
Am:%02d/%02d/%04d%s	L:%02d/%02d/%04d%s
Am:10/10/2026	L:10/10/2026
DHT11: LOI	DHT11: ERROR
Kiem tra day	Check wiring
Nhiet: 	Temp: 
Do am: 	RH: 
Chua co so do	No readings yet
Cho cam bien...	Waiting sensor
WiFi: MAT MANG	WiFi: OFFLINE
"LOI"	"ERR"
"Nang"	"Sun"
"May"	"Cloud"
"Mua"	"Rain"
"Dong"	"Storm"
"Suong"	"Fog"
"Tuyet"	"Snow"
"Quang"	"Clear"
Chuc ngay tot lanh	Have a nice day!
Nho uong nuoc!	Stay hydrated!
Chuc ngay tot lanh	Have a nice day!
'''
def apply():
    pairs=[tuple(line.split('\t',1)) for line in PAIRS.strip().splitlines() if '\t' in line]
    files=[ROOT/'web/index.html',ROOT/'web/pro.js',ROOT/'environment_test/portal_config.h',ROOT/'environment_test/portal_web.h',ROOT/'environment_test/station_main.h',ROOT/'environment_test/weather.h']
    for p in files:
        text=p.read_text(encoding='utf-8')
        for a,b in sorted(pairs,key=lambda x:len(x[0]),reverse=True):text=text.replace(a,b)
        if p.suffix=='.html':text=text.replace('<html lang="vi"','<html lang="en"')
        text=text.replace("toLocaleString('vi-VN'","toLocaleString('en-GB'")
        p.write_text(text,encoding='utf-8')
    print('English source migration complete.')
if __name__=='__main__':apply()
