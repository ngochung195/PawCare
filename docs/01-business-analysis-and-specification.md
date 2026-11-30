# PAWCARE – TÀI LIỆU PHÂN TÍCH NGHIỆP VỤ & ĐẶC TẢ DỰ ÁN

- **Tên dự án:** PawCare
- **Slogan:** *A Shared Care Journey for Every Pet.*
- **Phiên bản tài liệu:** 1.0 (Prompt 1 – Business Analysis & Project Specification)
- **Kiến trúc mục tiêu:** Modular Monolith + Layered Architecture (Java 17, Spring Boot, Spring MVC, Thymeleaf, Spring Data JPA, Spring Security Session-based, MySQL, Spring Scheduling)
- **Phạm vi tài liệu:** Đặc tả nghiệp vụ hoàn chỉnh. Chưa bao gồm thiết kế cơ sở dữ liệu chi tiết và mã nguồn.

---

## 1. Tổng quan sản phẩm

**PawCare** là nền tảng web quản lý chăm sóc thú cưng theo mô hình **Household (Hộ gia đình / Nhóm chăm sóc chung)**. Thay vì để một cá nhân tự ghi nhớ mọi lịch trình cho ăn, uống thuốc, tiêm phòng hay chi phí nuôi thú cưng, PawCare tạo ra một không gian chung để các thành viên trong gia đình cùng theo dõi hồ sơ thú cưng, phân công lịch chăm sóc, ghi nhận nhật ký thực hiện thực tế, nhận nhắc việc tự động và quản lý chi phí minh bạch.

Một người dùng có thể tham gia nhiều Household khác nhau (ví dụ: *Gia đình nhà mình*, *Nhà bố mẹ*, *Nhóm chăm sóc thú cưng chung*), nhưng dữ liệu thú cưng, lịch sử sức khỏe, lịch chăm sóc và chi phí luôn được cô lập chặt chẽ theo từng Household.

---

## 2. Problem Statement

Trong thực tế, việc nuôi thú cưng trong gia đình có nhiều thành viên thường gặp các vấn đề phổ biến:

1. **Thông tin phân tán và dễ thất lạc:** Sổ tiêm phòng bằng giấy, đơn thuốc, ghi chú dị ứng và lịch sử khám bệnh thường bị thất lạc hoặc chỉ một người nắm giữ.
2. **Chăm sóc trùng lặp hoặc bị bỏ sót:** Không rõ ai đã cho ăn, ai đã cho uống thuốc hay đưa thú cưng đi dạo trong ngày, dẫn đến cho ăn hai lần hoặc quên liều thuốc theo chỉ định.
3. **Quên các mốc sức khỏe quan trọng:** Lịch tiêm nhắc lại, tẩy giun hoặc lịch tái khám thường cách nhau nhiều tuần/tháng nên rất dễ bị quên nếu không có nhắc việc chủ động.
4. **Thiếu minh bạch chi phí:** Chi phí thức ăn, phụ kiện, grooming và khám chữa bệnh phát sinh rải rác từ nhiều thành viên, khó tổng hợp ngân sách nuôi thú cưng hằng tháng.
5. **Thiếu ranh giới quyền quản lý:** Khi nhiều người cùng cập nhật dữ liệu, cần phân tách rõ ai có quyền quản lý thành viên/lưu trữ hồ sơ và ai chỉ tham gia chăm sóc hằng ngày.

---

## 3. Mục tiêu và giá trị mang lại

### Mục tiêu dự án
- Xây dựng ứng dụng web thực tế, nghiệp vụ chặt chẽ, bảo mật cô lập dữ liệu theo Household, đáp ứng yêu cầu Case Study Module 4 CodeGym và làm sản phẩm Portfolio chất lượng.
- Đảm bảo mọi dữ liệu chăm sóc và sức khỏe đều có lịch sử minh bạch, không bị ghi đè khi lịch trình thay đổi.

### Giá trị mang lại
- **Cho chủ nuôi chính (Household Owner):** Tập trung hóa toàn bộ hồ sơ thú cưng, chủ động phân công việc chăm sóc, kiểm soát thành viên và theo dõi chi phí theo tháng.
- **Cho thành viên gia đình (Household Member):** Biết rõ hôm nay cần làm gì cho thú cưng nào, xác nhận hoàn thành nhanh chóng để cả nhà cùng thấy, tra cứu ngay lịch sử sức khỏe/dị ứng khi cần.
- **Cho thú cưng:** Được chăm sóc đúng giờ, đúng lịch tiêm phòng/tái khám và hạn chế tối đa sai sót do thiếu thông tin giữa các thành viên.

---

## 4. Đối tượng sử dụng

| Nhóm đối tượng | Đặc điểm | Nhu cầu chính |
| :--- | :--- | :--- |
| **Gia đình nuôi thú cưng** | 2–6 thành viên cùng sống chung hoặc chia sẻ trách nhiệm chăm sóc 1 hoặc nhiều thú cưng. | Phân công lịch chăm sóc hằng ngày, tránh cho ăn/uống thuốc trùng hoặc sót, theo dõi chi phí chung. |
| **Cá nhân nuôi thú cưng** | 1 người sở hữu 1 Household riêng cho thú cưng của mình (vẫn có thể mời người thân hỗ trợ khi cần). | Lưu hồ sơ sức khỏe, sổ tiêm phòng, nhắc lịch chăm sóc và thống kê chi phí. |
| **Người hỗ trợ tạm thời (Người thân/Bạn cùng phòng)** | Tham gia vào một Household thông qua lời mời để phụ chăm sóc thú cưng. | Xem hướng dẫn, lịch chăm sóc được giao, đánh dấu hoàn thành và xem ghi chú dị ứng/sức khỏe. |
| **Quản trị viên hệ thống (Admin)** | Vận hành và giám sát toàn bộ nền tảng PawCare. | Quản lý tài khoản người dùng, khóa/mở khóa tài khoản vi phạm, giám sát tổng quan hệ thống (không can thiệp nghiệp vụ chăm sóc thường ngày của từng hộ). |

---

## 5. Phạm vi MVP

Phạm vi MVP tập trung giải quyết trọn vẹn 8 nhóm nghiệp vụ cốt lõi:

1. **Authentication & User Management:** Đăng ký, đăng nhập, đăng xuất (Session-based), xem/cập nhật hồ sơ cá nhân, đổi mật khẩu, phân quyền hệ thống `USER` và `ADMIN`.
2. **Household Management:** Tạo Household, chọn Household đang làm việc (Active Household), mời thành viên qua email (tạo lời mời có trạng thái và hạn sử dụng), chấp nhận/từ chối lời mời, xem danh sách thành viên, phân quyền `OWNER` / `MEMBER`, xóa thành viên hoặc rời Household.
3. **Pet Management:** Thêm, xem, sửa, lưu trữ (Archive/Restore) hồ sơ thú cưng thuộc Household; quản lý ảnh đại diện và thông tin cơ bản (tên, loài, giống, giới tính, ngày sinh, cân nặng, màu lông, ghi chú).
4. **Health Management:** Quản lý thông tin dị ứng/bệnh nền, lịch sử khám bệnh, lịch sử & lịch hẹn tiêm phòng, ghi chú từ bác sĩ/chủ nuôi, hiển thị Timeline sức khỏe theo từng thú cưng kèm cảnh báo miễn trừ trách nhiệm y tế.
5. **Care Schedule & Care Logs:** Tạo lịch chăm sóc (cho ăn, uống thuốc theo chỉ định có sẵn, tắm, vệ sinh, đi dạo, tái khám), hỗ trợ lịch một lần và lịch lặp lại (hằng ngày, hằng tuần, hằng tháng), phân công thành viên, đánh dấu Hoàn thành / Bỏ lỡ / Hủy. Mỗi lần thực hiện tạo một bản ghi `CareLog` độc lập, bất biến lịch sử.
6. **Reminder & Notification:** Tự động sinh nhắc việc bằng Spring Scheduling cho lịch chăm sóc sắp tới, lịch tiêm phòng và lịch tái khám; hiển thị thông báo trong ứng dụng (in-app), đánh dấu đã đọc; chống gửi trùng; tự động vô hiệu hóa/cập nhật nhắc việc khi lịch nguồn bị sửa hoặc hủy.
7. **Expense Tracking:** Ghi nhận, sửa, xóa chi phí chăm sóc gắn với Household và Pet (hoặc chi phí chung cho thú cưng trong Household theo danh mục), lọc và tổng hợp chi phí theo tháng và theo danh mục/thú cưng.
8. **Dashboard & Statistics:** Trang tổng quan theo Active Household gồm tổng số thú cưng đang hoạt động, công việc hôm nay, lịch sắp tới, nhật ký chăm sóc gần đây, thống kê chi phí tháng hiện tại và các thông tin sức khỏe cần chú ý (dị ứng, mũi tiêm/tái khám sắp tới).

---

## 6. Các tính năng ngoài MVP

Các tính năng sau **không nằm trong phạm vi MVP** để đảm bảo độ tập trung, tránh phức tạp hóa không cần thiết:

- **AI chẩn đoán bệnh, gợi ý đơn thuốc hoặc chatbot y tế:** Rủi ro pháp lý và sai lệch định hướng sản phẩm.
- **Thanh toán trực tuyến, chia tiền tự động (Splitwise/Ví điện tử) hoặc hóa đơn điện tử.**
- **Tích hợp trực tiếp với hệ thống phòng khám thú y / đặt lịch bác sĩ bên thứ ba.**
- **Nền tảng thuê Pet Sitter chuyên nghiệp, đánh giá dịch vụ, định vị GPS đi dạo.**
- **Kiến trúc Microservices, Frontend SPA (React/Angular/Vue) hoặc ứng dụng Mobile Native.**
- **Thông báo Email / SMS / Push Notification thật qua dịch vụ bên thứ ba:** Để giai đoạn mở rộng sau MVP (trong MVP chỉ dùng In-App Notification; luồng Quên/Đặt lại mật khẩu qua Email sẽ được xem xét như tùy chọn mở rộng — xem mục Giả định).

---

## 7. Danh sách Actor

Hệ thống tách bạch nghiêm ngặt giữa **Quyền toàn hệ thống (System Role)** và **Quyền trong từng Household (Household Role)**. Không được dùng System Role để thay thế kiểm tra quyền theo Household.

### A. Quyền toàn hệ thống (System Role)

| Actor / Role | Mô tả | Phạm vi quyền |
| :--- | :--- | :--- |
| **Guest (Khách chưa đăng nhập)** | Người truy cập trang công khai. | Xem trang giới thiệu (Landing), đăng ký tài khoản, đăng nhập. Không truy cập được bất kỳ dữ liệu Household nào. |
| **USER (Người dùng đã xác thực)** | Tài khoản tiêu chuẩn của người nuôi thú cưng. | Quản lý hồ sơ cá nhân, đổi mật khẩu, tạo Household mới, xem & phản hồi lời mời tham gia Household, thao tác trong các Household mà mình là thành viên đang hoạt động. |
| **ADMIN (Quản trị viên hệ thống)** | Tài khoản quản trị vận hành nền tảng. | Quản lý danh sách người dùng (xem, khóa/mở khóa tài khoản), xem thống kê tổng quan hệ thống. **Lưu ý:** ADMIN không tự động có quyền sửa dữ liệu Pet/Care/Expense của một Household trừ khi chính tài khoản đó cũng là thành viên của Household đó. |

### B. Quyền trong từng Household (Household Role)

Một `USER` có thể là `OWNER` ở Household A nhưng đồng thời là `MEMBER` ở Household B.

| Household Role | Mô tả | Quyền hạn cụ thể trong Household |
| :--- | :--- | :--- |
| **HOUSEHOLD OWNER** | Người tạo Household hoặc được chuyển/cấp quyền quản trị hộ. | Toàn quyền trong Household: sửa thông tin Household, mời thành viên, hủy lời mời, thay đổi vai trò (`OWNER` ↔ `MEMBER`), xóa thành viên, thêm/sửa/lưu trữ/khôi phục Pet, quản lý toàn bộ Health/CareSchedule/CareLog/Expense của Household. |
| **HOUSEHOLD MEMBER** | Thành viên tham gia chăm sóc trong Household. | Xem toàn bộ thông tin Household, danh sách thành viên, hồ sơ Pet, Health Timeline, Care Schedule, Care Log, Expense và Dashboard của Household; thêm/sửa hồ sơ sức khỏe (khám bệnh, tiêm phòng, ghi chú); tạo/cập nhật lịch chăm sóc và đánh dấu hoàn thành/bỏ lỡ công việc; ghi nhận chi phí và sửa/xóa chi phí do chính mình tạo; tự rời khỏi Household. **Không có quyền:** mời/xóa thành viên, đổi vai trò, sửa cài đặt Household, lưu trữ/xóa Pet hoặc xóa chi phí của người khác. |

### C. Tác nhân hệ thống (System Actor)

| Actor | Mô tả |
| :--- | :--- |
| **Reminder Scheduler (Spring Scheduling)** | Tiến trình nền chạy định kỳ để quét lịch chăm sóc, lịch tiêm phòng và lịch tái khám sắp đến hạn, sinh bản ghi Reminder/Notification trong ứng dụng và đánh dấu các công việc quá hạn chưa thực hiện. |

---

## 8. User Stories

### 8.1. Authentication & User Management
- **US-01:** Là Guest, tôi muốn đăng ký tài khoản bằng email, họ tên và mật khẩu để bắt đầu sử dụng PawCare.
- **US-02:** Là User, tôi muốn đăng nhập và đăng xuất an toàn bằng phiên làm việc (Session) để bảo vệ thông tin gia đình.
- **US-03:** Là User, tôi muốn cập nhật họ tên, số điện thoại và ảnh đại diện của mình để các thành viên khác trong Household dễ nhận diện.
- **US-04:** Là User, tôi muốn đổi mật khẩu khi biết mật khẩu hiện tại để bảo vệ tài khoản.
- **US-05:** Là Admin, tôi muốn xem danh sách người dùng và khóa/mở khóa tài khoản vi phạm để đảm bảo an toàn hệ thống.

### 8.2. Household Management
- **US-06:** Là User, tôi muốn tạo một Household mới và tự động trở thành Owner để bắt đầu quản lý thú cưng của gia đình.
- **US-07:** Là Household Owner, tôi muốn mời người thân tham gia Household bằng email để cùng chăm sóc thú cưng.
- **US-08:** Là User được mời, tôi muốn xem danh sách lời mời đang chờ và chọn Chấp nhận hoặc Từ chối để quyết định tham gia Household hay không.
- **US-09:** Là User thuộc nhiều Household, tôi muốn chuyển đổi nhanh giữa các Household để xem và thao tác đúng dữ liệu từng nhà.
- **US-10:** Là Household Owner, tôi muốn quản lý thành viên (thăng/giáng vai trò, xóa thành viên) và hủy lời mời đang chờ để kiểm soát quyền truy cập.
- **US-11:** Là Household Member/Owner, tôi muốn rời khỏi Household khi không còn tham gia chăm sóc nữa (nhưng không được làm Household mất Owner cuối cùng).

### 8.3. Pet Management
- **US-12:** Là Household Owner, tôi muốn thêm hồ sơ thú cưng đầy đủ thông tin (tên, ảnh, loài, giống, giới tính, ngày sinh, cân nặng, màu lông, ghi chú) để cả nhà cùng tra cứu.
- **US-13:** Là Household Owner, tôi muốn chỉnh sửa thông tin thú cưng (ví dụ cập nhật cân nặng mới) để hồ sơ luôn chính xác.
- **US-14:** Là Household Owner, tôi muốn lưu trữ (Archive) hồ sơ thú cưng thay vì xóa cứng để giữ lại toàn bộ lịch sử sức khỏe, chăm sóc và chi phí cũ.
- **US-15:** Là Household Member, tôi muốn xem danh sách và chi tiết hồ sơ thú cưng trong Household để nắm rõ đặc điểm từng bé.

### 8.4. Health Management
- **US-16:** Là thành viên Household, tôi muốn ghi nhận thông tin dị ứng, bệnh sử nền và ghi chú quan trọng của thú cưng để mọi người tránh sai sót khi chăm sóc.
- **US-17:** Là thành viên Household, tôi muốn lưu lịch sử khám bệnh (ngày khám, cơ sở/bác sĩ, triệu chứng/kết luận do bác sĩ cung cấp, đơn thuốc/hướng dẫn đã có, ngày tái khám) để dễ tra cứu lại.
- **US-18:** Là thành viên Household, tôi muốn quản lý sổ tiêm phòng (tên vắc-xin, ngày tiêm, ngày tiêm nhắc dự kiến, nơi tiêm) để không bỏ lỡ mũi nhắc lại.
- **US-19:** Là thành viên Household, tôi muốn xem Timeline sức khỏe theo thứ tự thời gian của từng thú cưng để nắm nhanh toàn bộ quá trình y tế.

### 8.5. Care Schedule & Care Logs
- **US-20:** Là thành viên Household, tôi muốn tạo lịch chăm sóc (cho ăn, uống thuốc theo chỉ định, tắm, vệ sinh, đi dạo, tái khám) với tần suất một lần hoặc lặp lại và phân công người phụ trách.
- **US-21:** Là thành viên Household, tôi muốn đánh dấu một công việc chăm sóc là Hoàn thành, Bỏ lỡ hoặc Hủy (kèm ghi chú) để hệ thống tạo một `CareLog` riêng lưu giữ lịch sử.
- **US-22:** Là thành viên Household, tôi muốn xem danh sách công việc hôm nay và lịch sử `CareLog` để biết rõ ai đã chăm sóc thú cưng vào lúc nào.

### 8.6. Reminder & Notification
- **US-23:** Là thành viên Household, tôi muốn nhận thông báo trong ứng dụng trước/đến giờ chăm sóc, ngày tiêm phòng nhắc lại hoặc ngày tái khám để không bị quên.
- **US-24:** Là thành viên Household, tôi muốn xem danh sách thông báo, số lượng chưa đọc và đánh dấu đã đọc để theo dõi các nhắc nhở mới.

### 8.7. Expense Tracking
- **US-25:** Là thành viên Household, tôi muốn ghi nhận chi phí nuôi thú cưng theo danh mục (thức ăn, y tế/thuốc, tiêm phòng, grooming, phụ kiện, khác) gắn với thú cưng và Household.
- **US-26:** Là thành viên Household, tôi muốn xem danh sách chi phí và tổng chi phí theo tháng (lọc theo tháng, thú cưng, danh mục) để kiểm soát ngân sách.

### 8.8. Dashboard & Statistics
- **US-27:** Là thành viên Household, tôi muốn xem Dashboard tổng hợp (số thú cưng, việc hôm nay, lịch sắp tới, nhật ký gần đây, chi phí tháng này, cảnh báo sức khỏe cần chú ý) ngay sau khi đăng nhập.

---

## 9. Functional Requirements

| Mã | Module | Yêu cầu chức năng chi tiết |
| :--- | :--- | :--- |
| **FR-01** | Auth & User | Đăng ký tài khoản với email duy nhất, kiểm tra định dạng email và độ mạnh mật khẩu; mã hóa mật khẩu bằng BCrypt; đăng nhập/đăng xuất qua Spring Security Session; cập nhật hồ sơ cá nhân; đổi mật khẩu yêu cầu xác thực mật khẩu cũ. |
| **FR-02** | Admin | Trang quản trị riêng cho `ADMIN` (`/admin/**`): xem danh sách User, tìm kiếm/lọc theo trạng thái, khóa (`LOCKED`) hoặc mở khóa (`ACTIVE`) tài khoản (không cho phép Admin tự khóa chính mình). |
| **FR-03** | Household | Tạo Household mới (tự động gán người tạo làm `OWNER`); xem danh sách Household đang tham gia; chuyển đổi Active Household; cập nhật tên/mô tả Household (chỉ `OWNER`); xóa/lưu trữ Household khi không còn nhu cầu (chỉ `OWNER`). |
| **FR-04** | Invitation & Member | `OWNER` gửi lời mời bằng email (có thời hạn mặc định 7 ngày) và có thể hủy lời mời đang `PENDING`; người được mời xem danh sách lời mời gửi đến email của mình và chọn `ACCEPT` hoặc `DECLINE`; `OWNER` thay đổi vai trò thành viên (`OWNER`/`MEMBER`) và loại thành viên khỏi Household; thành viên tự rời Household. |
| **FR-05** | Pet | CRUD hồ sơ thú cưng trong phạm vi Active Household (Owner: thêm/sửa/lưu trữ/khôi phục; Member: xem); hỗ trợ tải ảnh đại diện hợp lệ (giới hạn định dạng JPG/PNG/WebP và dung lượng); hỗ trợ lọc thú cưng đang hoạt động (`ACTIVE`) và đã lưu trữ (`ARCHIVED`). |
| **FR-06** | Health | Quản lý 3 nhóm thông tin sức khỏe gắn với Pet: (1) Hồ sơ nền (dị ứng, bệnh sử, ghi chú đặc biệt), (2) Lịch sử khám bệnh (kèm ngày tái khám tùy chọn), (3) Lịch sử tiêm phòng (kèm ngày tiêm nhắc tùy chọn). Tổng hợp thành Health Timeline sắp xếp giảm dần theo thời gian. Hiển thị thông báo miễn trừ trách nhiệm y tế trên giao diện Health. |
| **FR-07** | Care Schedule | Tạo/sửa/tạm dừng/hủy lịch chăm sóc gắn với Pet (đang `ACTIVE`), loại công việc (`FEEDING`, `MEDICATION`, `BATHING`, `HYGIENE`, `WALKING`, `VET_CHECKUP`), thời điểm thực hiện, tần suất lặp (`ONCE`, `DAILY`, `WEEKLY`, `MONTHLY`), người được phân công (phải là thành viên `ACTIVE` của Household). |
| **FR-08** | Care Logs | Ghi nhận kết quả thực hiện từng mốc công việc (`COMPLETED`, `MISSED`, `SKIPPED/CANCELLED`) kèm người thực hiện, thời điểm thực hiện và ghi chú. Mỗi lần hoàn thành tạo một bản ghi `CareLog` mới độc lập. Hỗ trợ lọc lịch sử `CareLog` theo Pet, loại công việc và khoảng thời gian. |
| **FR-09** | Reminder & Notification | Spring Scheduling định kỳ quét: (a) Care Schedule sắp đến hạn, (b) Lịch tiêm phòng sắp đến ngày nhắc (ví dụ trước 7 ngày và đúng ngày), (c) Lịch tái khám sắp đến (ví dụ trước 3 ngày và đúng ngày). Tạo In-App Notification cho thành viên được phân công (hoặc toàn bộ thành viên Household nếu lịch không chỉ định người cụ thể). Chống trùng bằng khóa nghiệp vụ duy nhất theo `(nguồn, mốc thời gian, người nhận)`. Tự động hủy/vô hiệu hóa reminder chưa gửi hoặc đánh dấu hết hiệu lực khi lịch nguồn bị sửa/hủy hoặc Pet bị lưu trữ. |
| **FR-10** | Expense | Thêm/xem/sửa/xóa bản ghi chi phí gồm: số tiền (> 0), ngày chi, danh mục, mô tả, Pet (tùy chọn hoặc bắt buộc chọn 1 Pet/chung cho Household), người ghi nhận. Thống kê tổng chi phí theo tháng hiện tại và cho phép chọn tháng/năm để xem breakdown theo danh mục và theo thú cưng. |
| **FR-11** | Dashboard | Hiển thị trong ngữ cảnh Active Household: (1) Tổng số Pet `ACTIVE`, (2) Danh sách công việc hôm nay kèm trạng thái & nút đánh dấu hoàn thành nhanh, (3) Lịch sắp tới (7 ngày), (4) 5–10 `CareLog` gần nhất, (5) Tổng chi phí tháng hiện tại, (6) Khối "Sức khỏe cần chú ý" (tiêm phòng/tái khám sắp tới trong 14 ngày & thú cưng có ghi chú dị ứng). Nếu User chưa có Household nào, điều hướng tới màn hình khởi tạo/chấp nhận lời mời. |

---

## 10. Non-functional Requirements

1. **Bảo mật & Cô lập dữ liệu (Bắt buộc):**
   - Mọi truy vấn và thao tác dữ liệu (Pet, Health, CareSchedule, CareLog, Expense, Notification) phải kiểm tra quyền thành viên theo `Household` ở tầng Service (chống IDOR).
   - Bảo vệ CSRF của Spring Security bật mặc định cho mọi form POST/PUT/DELETE.
   - Mật khẩu băm bằng BCrypt; không lưu secret, DB password trong source code hay file commit.
   - Validation đầy đủ phía Server bằng Jakarta Validation; JavaScript chỉ hỗ trợ UX.
2. **Tính toàn vẹn lịch sử:**
   - Lịch sử chăm sóc (`CareLog`) và lịch sử sức khỏe không bị ghi đè khi lịch gốc thay đổi; Pet có dữ liệu liên quan không bị xóa cứng làm mất lịch sử.
3. **Độ tin cậy của Reminder Scheduler:**
   - Job chạy định kỳ phải có tính idempotent (chạy nhiều lần trong cùng khung giờ không tạo thông báo trùng).
   - Xử lý nhất quán theo một múi giờ chuẩn (mặc định `Asia/Ho_Chi_Minh`).
4. **Khả năng sử dụng & Responsive UI:**
   - Giao diện Thymeleaf responsive tốt trên Mobile (375px), Tablet (768px) và Desktop (1280px+), tuân thủ chuẩn tương phản và accessibility theo `@ui-ux-pro-max`.
5. **Hiệu năng:**
   - Các trang chính (Dashboard, Danh sách Pet, Danh sách công việc hôm nay) phản hồi dưới 500ms với quy mô dữ liệu hộ gia đình tiêu chuẩn (< 50 Pet, < 10.000 bản ghi log/expense), áp dụng phân trang cho các danh sách lịch sử và chi phí.
6. **Khả năng bảo trì & Kiểm thử:**
   - Tuân thủ Layered Architecture (Controller → Service → Repository), sử dụng DTO/Form Object, có Unit Test (JUnit 5 + Mockito) bao phủ các nghiệp vụ trọng yếu và kiểm tra quyền Household.
7. **Tuân thủ giới hạn y tế:**
   - Hiển thị rõ thông điệp: *"Thông tin sức khỏe trên PawCare chỉ nhằm mục đích lưu trữ và theo dõi theo hướng dẫn của bác sĩ thú y, không thay thế chẩn đoán hoặc kê đơn y khoa."*

---

## 11. Business Rules

- **BR-01 (Độc lập quyền hệ thống và quyền Household):** Vai trò `ADMIN` không mặc định cấp quyền truy cập/chỉnh sửa dữ liệu bên trong một Household nếu tài khoản đó không phải là thành viên đang hoạt động của Household đó.
- **BR-02 (Bảo vệ Owner cuối cùng):** Một Household luôn phải có ít nhất **01 `OWNER` đang hoạt động**. Hệ thống chặn hành động rời nhóm, xóa thành viên hoặc hạ quyền `OWNER` xuống `MEMBER` nếu đó là `OWNER` duy nhất còn lại (trừ khi Owner chọn lưu trữ/đóng toàn bộ Household).
- **BR-03 (Quy tắc lời mời):**
  - Chỉ `OWNER` mới được gửi hoặc hủy lời mời.
  - Không gửi lời mời cho email đã là thành viên `ACTIVE` của Household đó.
  - Không tồn tại đồng thời 2 lời mời ở trạng thái `PENDING` cho cùng một cặp `(Household, Email)`.
  - Lời mời có hạn sử dụng mặc định 7 ngày; quá hạn sẽ chuyển `EXPIRED` và không thể chấp nhận.
  - Chỉ đúng tài khoản có email khớp với lời mời mới có thể `ACCEPT` hoặc `DECLINE`.
- **BR-04 (Sở hữu thú cưng):** Một `Pet` tại một thời điểm chỉ thuộc duy nhất **01 Household**. Không hỗ trợ chia sẻ 1 Pet cho 2 Household cùng lúc trong MVP.
- **BR-05 (Lưu trữ thú cưng thay vì xóa cứng):** Khi `Pet` bị `ARCHIVE`, toàn bộ lịch sử Health, `CareLog` và `Expense` cũ được giữ nguyên ở chế độ chỉ đọc (read-only); các `CareSchedule` đang hoạt động của Pet tự động tạm dừng/hủy và không phát sinh Reminder mới.
- **BR-06 (Không chẩn đoán & không kê đơn):** Mọi bản ghi sức khỏe đều là thông tin do người dùng nhập lại từ bác sĩ thú y hoặc quá trình theo dõi thực tế. Hệ thống không tự sinh kết luận bệnh lý hay liều thuốc.
- **BR-07 (Bất biến lịch sử CareLog):**
  - Mỗi lần thực hiện một mốc lịch (dù là lịch một lần hay lịch lặp lại) phải tạo một bản ghi `CareLog` riêng gắn với ngày/mốc dự kiến (`scheduledAt`).
  - Khi chỉnh sửa hoặc hủy `CareSchedule`, các `CareLog` đã ghi nhận trước đó **không bị sửa đổi hay xóa**.
  - Chống thao tác trùng (double-complete): Trong cùng một mốc lịch (`scheduleId + occurrenceDate`), chỉ cho phép ghi nhận kết quả 1 lần; nếu một thành viên khác đã đánh dấu hoàn thành trước đó, hệ thống báo rõ ai đã hoàn thành lúc mấy giờ.
- **BR-08 (Phân công thành viên):** Người được phân công (`assignee`) trong `CareSchedule` phải là thành viên `ACTIVE` của cùng Household. Nếu thành viên đó rời hoặc bị xóa khỏi Household, các lịch đang giao cho họ tự động chuyển về trạng thái "Chưa phân công" (`assignee = null`) và thông báo cho `OWNER`.
- **BR-09 (Chống trùng & đồng bộ Reminder):**
  - Mỗi nhắc nhở được định danh duy nhất theo `(sourceType, sourceId, triggerAt/occurrenceDate, recipientUserId)`.
  - Nếu `CareSchedule` đã có `CareLog` ở trạng thái `COMPLETED`/`CANCELLED` trước thời điểm nhắc, hệ thống không gửi Reminder cho mốc đó nữa.
  - Nếu `CareSchedule`, lịch tiêm phòng hoặc lịch tái khám bị thay đổi thời gian hoặc hủy, các Reminder chưa phát sinh/chưa hết hạn tương ứng phải được hủy hoặc tái tính toán.
- **BR-10 (Quyền với Chi phí):** `OWNER` có quyền sửa/xóa mọi chi phí trong Household; `MEMBER` chỉ được sửa/xóa chi phí do chính mình tạo. Số tiền phải lớn hơn 0 và ngày chi không được để trống. Nếu Pet đã bị `ARCHIVE`, vẫn giữ nguyên chi phí cũ trong thống kê nhưng không cho tạo chi phí mới gắn với Pet đó.

---

## 12. Use Case Description

### UC-01: Đăng ký & Khởi tạo Household đầu tiên
- **Actor:** Guest → User
- **Tiền điều kiện:** Email chưa tồn tại trong hệ thống.
- **Luồng chính:**
  1. Guest truy cập trang Đăng ký, nhập Họ tên, Email, Mật khẩu, Xác nhận mật khẩu.
  2. Hệ thống validate dữ liệu phía server, kiểm tra trùng email, mã hóa mật khẩu và tạo tài khoản `USER` ở trạng thái `ACTIVE`.
  3. User đăng nhập; hệ thống phát hiện User chưa thuộc Household nào nên điều hướng tới màn hình Onboarding (tạo Household mới hoặc chấp nhận lời mời đang chờ nếu có).
  4. User nhập tên Household và xác nhận → Hệ thống tạo Household, gán User làm `OWNER` và đặt làm Active Household, sau đó chuyển vào Dashboard.
- **Luồng thay thế:** Email đã tồn tại → báo lỗi thân thiện tại form; mật khẩu không khớp → giữ lại trường hợp lệ và báo lỗi.

### UC-02: Mời thành viên & Phản hồi lời mời
- **Actor:** Household Owner, Invited User
- **Tiền điều kiện:** Owner đang ở Active Household; email mời chưa là thành viên `ACTIVE` và chưa có lời mời `PENDING` còn hạn.
- **Luồng chính:**
  1. Owner vào trang Quản lý thành viên, nhập email người được mời và chọn vai trò mặc định (`MEMBER`).
  2. Hệ thống tạo bản ghi `HouseholdInvitation` trạng thái `PENDING`, hạn 7 ngày. (Nếu email đã có tài khoản PawCare, tạo thêm In-App Notification báo có lời mời mới).
  3. Người được mời đăng nhập vào PawCare (hoặc đăng ký bằng đúng email đó), vào mục Lời mời.
  4. Người được mời chọn **Chấp nhận** → Hệ thống kiểm tra lời mời còn `PENDING` và chưa quá hạn → tạo bản ghi `HouseholdMember` (`ACTIVE`), cập nhật lời mời thành `ACCEPTED`, thông báo cho Owner.
- **Luồng ngoại lệ:**
  - Người được mời chọn **Từ chối** → Lời mời chuyển `DECLINED`.
  - Quá 7 ngày chưa phản hồi → Lời mời chuyển `EXPIRED`, nút Chấp nhận bị vô hiệu hóa.
  - Owner bấm **Hủy lời mời** trước khi người nhận phản hồi → Lời mời chuyển `CANCELLED`.

### UC-03: Tạo lịch chăm sóc lặp lại & Ghi nhận CareLog
- **Actor:** Household Owner / Household Member
- **Tiền điều kiện:** Pet thuộc Active Household và đang ở trạng thái `ACTIVE`.
- **Luồng chính:**
  1. Thành viên chọn Pet, nhập tiêu đề, loại công việc (vd: *Cho ăn sáng*, *Uống thuốc theo chỉ định*), giờ thực hiện, tần suất lặp (`DAILY` / `WEEKLY` / `MONTHLY` / `ONCE`), ngày bắt đầu, ngày kết thúc (tùy chọn) và người phụ trách (tùy chọn).
  2. Hệ thống validate và lưu `CareSchedule` ở trạng thái `ACTIVE`.
  3. Đến ngày thực hiện, công việc xuất hiện trong mục "Công việc hôm nay" trên Dashboard và trang Lịch chăm sóc.
  4. Một thành viên bấm **Hoàn thành** (hoặc **Bỏ lỡ** / **Hủy**) và nhập ghi chú tùy chọn.
  5. Hệ thống kiểm tra mốc `(scheduleId, occurrenceDate)` chưa có `CareLog` → tạo bản ghi `CareLog` mới lưu người thực hiện, thời gian thực tế, trạng thái và ghi chú.
- **Luồng ngoại lệ:** Hai thành viên mở Dashboard cùng lúc và bấm Hoàn thành cho cùng một mốc → Người thứ nhất thành công; người thứ hai nhận thông báo *"Công việc này đã được [Tên thành viên] hoàn thành lúc HH:mm"* và giao diện tự cập nhật.

### UC-04: Quản lý hồ sơ sức khỏe & Tiêm phòng
- **Actor:** Household Owner / Household Member
- **Tiền điều kiện:** Pet thuộc Active Household và đang ở trạng thái `ACTIVE`.
- **Luồng chính:**
  1. Thành viên mở trang Chi tiết Pet → tab Sức khỏe.
  2. Thêm bản ghi Khám bệnh (ngày khám, cơ sở thú y, ghi chú bác sĩ, ngày tái khám) hoặc Tiêm phòng (tên vắc-xin, ngày tiêm, ngày tiêm nhắc).
  3. Hệ thống lưu bản ghi, cập nhật Health Timeline theo thứ tự thời gian.
  4. Nếu có ngày tái khám hoặc ngày tiêm nhắc trong tương lai, lịch này tự động nằm trong phạm vi quét của Reminder Scheduler và khối "Sức khỏe cần chú ý" trên Dashboard.

### UC-05: Sinh Reminder & Gửi thông báo trong ứng dụng
- **Actor:** Reminder Scheduler (Hệ thống)
- **Tiền điều kiện:** Tiến trình Spring Scheduling chạy định kỳ (ví dụ mỗi 5–15 phút).
- **Luồng chính:**
  1. Scheduler quét các `CareSchedule` đang `ACTIVE` sắp đến giờ (ví dụ trong 30 phút tới) chưa có `CareLog` cho mốc đó, cùng các lịch tiêm phòng (còn ≤ 7 ngày) và tái khám (còn ≤ 3 ngày).
  2. Với mỗi đối tượng đủ điều kiện, hệ thống sinh khóa chống trùng (dedup key) theo `(sourceType, sourceId, occurrenceDate/milestone, recipientId)`.
  3. Nếu khóa chưa tồn tại, tạo bản ghi Notification ở trạng thái `UNREAD`.
  4. Đồng thời, với các mốc `CareSchedule` đã quá hạn cuối ngày mà chưa có `CareLog`, có thể tự động đánh dấu cảnh báo quá hạn hoặc sinh `CareLog` trạng thái `MISSED` (theo cấu hình quy tắc hệ thống).

### UC-06: Ghi nhận & Thống kê chi phí theo tháng
- **Actor:** Household Owner / Household Member
- **Tiền điều kiện:** User là thành viên `ACTIVE` của Active Household.
- **Luồng chính:**
  1. Thành viên nhập khoản chi: số tiền, ngày chi, danh mục, chọn Pet (hoặc chi phí chung cho thú cưng trong Household), ghi chú.
  2. Hệ thống kiểm tra Pet (nếu chọn) thuộc đúng Active Household và đang `ACTIVE`, số tiền > 0, sau đó lưu bản ghi gắn với người tạo.
  3. Khi mở trang Chi phí hoặc Dashboard, hệ thống tính tổng chi phí tháng đang chọn, phân bổ theo danh mục và theo từng thú cưng.

---

## 13. Acceptance Criteria

1. **Cô lập dữ liệu Household (Bắt buộc):**
   - *Given* User A thuộc Household 1 và không thuộc Household 2,
   - *When* User A cố truy cập URL xem/sửa Pet, Health, CareSchedule hoặc Expense thuộc Household 2 (thay đổi ID trên URL hoặc form),
   - *Then* hệ thống từ chối truy cập (HTTP 403 Forbidden hoặc trang báo không có quyền) và không lộ bất kỳ dữ liệu nào của Household 2.
2. **Bảo vệ Owner cuối cùng:**
   - *Given* Household H chỉ còn duy nhất 1 `OWNER`,
   - *When* Owner đó bấm "Rời Household" hoặc tự hạ quyền xuống `MEMBER`,
   - *Then* hệ thống chặn thao tác và yêu cầu chỉ định một `OWNER` khác trước (hoặc lưu trữ Household).
3. **Bất biến CareLog & Chống hoàn thành trùng:**
   - *Given* lịch cho ăn lặp lại hằng ngày đã có 5 `CareLog` của 5 ngày trước,
   - *When* thành viên sửa giờ cho ăn hoặc hủy lịch này,
   - *Then* cả 5 `CareLog` cũ vẫn giữ nguyên đầy đủ thông tin; và nếu 2 thành viên cùng bấm Hoàn thành cho mốc hôm nay, chỉ tạo duy nhất 1 `CareLog`.
4. **Chống trùng Reminder & Đồng bộ khi hủy lịch:**
   - *Given* một lịch chăm sóc lúc 18:00 và Scheduler chạy nhiều chu kỳ trước 18:00,
   - *When* Scheduler quét lặp lại,
   - *Then* người nhận chỉ nhận đúng 01 thông báo cho mốc 18:00 hôm đó; và nếu lịch bị hủy lúc 17:00 (trước khi gửi nhắc), không có thông báo nào được tạo.
5. **Lưu trữ Pet thay vì mất dữ liệu:**
   - *Given* Pet "Milo" đã có lịch sử tiêm phòng, `CareLog` và chi phí,
   - *When* Owner lưu trữ (Archive) Milo,
   - *Then* Milo không còn xuất hiện trong danh sách Pet đang hoạt động, các lịch chăm sóc `ACTIVE` của Milo ngừng sinh nhắc việc, nhưng lịch sử sức khỏe, `CareLog` và thống kê chi phí cũ vẫn còn nguyên vẹn.
6. **Validation & Trải nghiệm lỗi:**
   - *Given* người dùng nhập dữ liệu không hợp lệ (số tiền ≤ 0, ngày sinh ở tương lai, email sai định dạng, bỏ trống tên Pet),
   - *When* gửi form,
   - *Then* server từ chối lưu, trả lại đúng form kèm thông báo lỗi rõ ràng theo từng trường và giữ nguyên các giá trị hợp lệ đã nhập.

---

## 14. Luồng nghiệp vụ chính

### 14.1. Luồng Onboarding & Mời thành viên Household

```mermaid
flowchart TD
    A["Người dùng đăng ký / đăng nhập"] --> B{"Có lời mời PENDING khớp email?"}
    B -- "Có" --> C["Hiển thị danh sách lời mời"]
    B -- "Không" --> D{"Đã thuộc Household nào chưa?"}
    C --> E{"Chấp nhận hay Từ chối?"}
    E -- "Chấp nhận" --> F["Thêm vào HouseholdMember (ACTIVE)"]
    E -- "Từ chối" --> G["Cập nhật Invitation = DECLINED"]
    D -- "Chưa" --> H["Tạo Household mới -> Gán OWNER"]
    D -- "Rồi" --> I["Chọn Active Household -> Vào Dashboard"]
    F --> I
    G --> D
    H --> I
```

### 14.2. Luồng Care Schedule → Reminder → CareLog

```mermaid
flowchart LR
    S["Tạo CareSchedule (ACTIVE)"] --> D["Xuất hiện ở Công việc hôm nay"]
    S --> J["Reminder Scheduler quét định kỳ"]
    J --> K{"Đã có CareLog hoặc Reminder cùng mốc?"}
    K -- "Chưa" --> N["Tạo In-App Notification (UNREAD)"]
    K -- "Rồi" --> Z["Bỏ qua (Chống trùng)"]
    D --> U["Thành viên bấm Hoàn thành / Bỏ lỡ / Hủy"]
    U --> C{"Mốc này đã có CareLog?"}
    C -- "Chưa" --> L["Tạo CareLog mới (Bất biến lịch sử)"]
    C -- "Rồi" --> W["Thông báo đã có người xử lý"]
```

### 14.3. Luồng Kiểm tra quyền theo Household (Mọi Request nghiệp vụ)

```mermaid
flowchart TD
    R["HTTP Request vào Controller"] --> A["Spring Security kiểm tra Session đăng nhập"]
    A -- "Chưa đăng nhập" --> L["Chuyển hướng /login"]
    A -- "Đã đăng nhập" --> H["Service kiểm tra User là thành viên ACTIVE của Household chứa tài nguyên"]
    H -- "Không hợp lệ" --> F["Trả về 403 Forbidden"]
    H -- "Hợp lệ" --> P{"Thao tác yêu cầu quyền OWNER?"}
    P -- "Có & User là MEMBER" --> F
    P -- "Đủ quyền" --> E["Thực thi nghiệp vụ & Trả kết quả"]
```

---

## 15. Danh sách trạng thái và quy tắc chuyển trạng thái

### 15.1. Trạng thái Tài khoản (`User`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `ACTIVE` | Tài khoản hoạt động bình thường. | `ACTIVE` → `LOCKED` (do Admin khóa) |
| `LOCKED` | Tài khoản bị khóa, không thể đăng nhập. | `LOCKED` → `ACTIVE` (do Admin mở khóa) |

### 15.2. Trạng thái Lời mời (`HouseholdInvitation`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `PENDING` | Đang chờ người được mời phản hồi (hạn 7 ngày). | `PENDING` → `ACCEPTED`, `DECLINED`, `CANCELLED`, `EXPIRED` |
| `ACCEPTED` | Người được mời đã đồng ý và trở thành thành viên. | *Trạng thái kết thúc* |
| `DECLINED` | Người được mời đã từ chối. | *Trạng thái kết thúc* |
| `CANCELLED` | Owner đã thu hồi lời mời. | *Trạng thái kết thúc* |
| `EXPIRED` | Quá hạn 7 ngày chưa phản hồi. | *Trạng thái kết thúc* |

### 15.3. Trạng thái Thành viên (`HouseholdMember`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `ACTIVE` | Đang là thành viên chính thức của Household. | `ACTIVE` → `LEFT` (tự rời) hoặc `REMOVED` (bị Owner xóa) |
| `LEFT` | Đã chủ động rời Household. | Có thể tham gia lại qua lời mời mới → `ACTIVE` |
| `REMOVED` | Đã bị Owner gỡ khỏi Household. | Có thể tham gia lại qua lời mời mới → `ACTIVE` |

### 15.4. Trạng thái Thú cưng (`Pet`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `ACTIVE` | Đang được chăm sóc trong Household. | `ACTIVE` → `ARCHIVED` (chỉ Owner) |
| `ARCHIVED` | Đã lưu trữ (read-only, dừng lịch & nhắc việc mới). | `ARCHIVED` → `ACTIVE` (khôi phục bởi Owner) |

### 15.5. Trạng thái Lịch chăm sóc (`CareSchedule`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `ACTIVE` | Đang hiệu lực, hiển thị trên lịch và sinh nhắc việc. | `ACTIVE` → `PAUSED`, `COMPLETED` (với lịch `ONCE` hoặc hết hạn lặp), `CANCELLED` |
| `PAUSED` | Tạm dừng, không sinh nhắc việc mới. | `PAUSED` → `ACTIVE`, `CANCELLED` |
| `COMPLETED` | Đã kết thúc vòng đời lịch (ví dụ lịch 1 lần đã xong). | *Trạng thái kết thúc* |
| `CANCELLED` | Đã hủy lịch (giữ nguyên các `CareLog` cũ). | *Trạng thái kết thúc* |

### 15.6. Trạng thái Nhật ký chăm sóc (`CareLog`)
| Trạng thái | Ý nghĩa | Quy tắc |
| :--- | :--- | :--- |
| `COMPLETED` | Đã hoàn thành công việc. | Không xóa, chỉ cho phép bổ sung/sửa ghi chú trong phạm vi quyền (hoặc giữ bất biến trạng thái). |
| `MISSED` | Bỏ lỡ (người dùng đánh dấu hoặc hệ thống đánh dấu sau khi quá hạn). | Có thể cập nhật sang `COMPLETED` nếu thực hiện bù trong cùng ngày (kèm ghi chú). |
| `CANCELLED` | Bỏ qua riêng mốc ngày hôm đó (không hủy cả chuỗi lịch lặp). | *Trạng thái kết thúc cho mốc ngày đó* |

### 15.7. Trạng thái Thông báo (`Notification`)
| Trạng thái | Ý nghĩa | Chuyển đổi hợp lệ |
| :--- | :--- | :--- |
| `UNREAD` | Chưa đọc, tính vào badge số lượng thông báo mới. | `UNREAD` → `READ`, `DISMISSED` |
| `READ` | Đã đọc. | `READ` → `DISMISSED` |
| `DISMISSED` | Đã ẩn hoặc bị vô hiệu hóa do lịch nguồn thay đổi/hủy. | *Trạng thái kết thúc* |

---

## 16. Rủi ro nghiệp vụ và cách xử lý

| Rủi ro nghiệp vụ | Mức độ | Cách xử lý trong thiết kế & triển khai |
| :--- | :--- | :--- |
| **Rò rỉ dữ liệu chéo Household (IDOR)** khi người dùng đổi ID trên URL/form. | Cao | Xây dựng `HouseholdAccessGuard` ở tầng Service; mọi query lấy tài nguyên đều lọc/kiểm chứng `householdId` so với danh sách Household `ACTIVE` của user hiện tại. Viết Unit/Integration Test riêng cho các case truy cập trái phép. |
| **Household mất Owner cuối cùng** dẫn đến không ai quản lý được nhóm. | Cao | Bắt buộc kiểm tra số lượng `OWNER` đang `ACTIVE` trong transaction trước khi rời nhóm, xóa thành viên hoặc hạ quyền. |
| **Gửi trùng thông báo** khi Spring Scheduling chạy nhiều lần hoặc restart server. | Trung bình | Áp dụng khóa duy nhất (Unique Constraint / dedup key) ở DB cho Reminder/Notification theo `(sourceType, sourceId, occurrenceKey, recipientUserId)`. |
| **Thông báo "ma"** vẫn gửi dù lịch đã sửa giờ, đã hủy hoặc công việc đã hoàn thành. | Trung bình | Trước khi phát hành nhắc việc, Scheduler kiểm tra lại trạng thái `CareSchedule`, trạng thái `Pet` và sự tồn tại của `CareLog` cho mốc đó. Khi sửa/hủy lịch, cập nhật/vô hiệu hóa các nhắc việc tương ứng. |
| **Hai thành viên cùng bấm hoàn thành 1 công việc** (race condition). | Trung bình | Ràng buộc duy nhất ở mức dữ liệu cho `(careScheduleId, occurrenceDate)` trên `CareLog`; bắt lỗi trùng và hiển thị thông báo rõ ai đã hoàn thành. |
| **Thành viên bị xóa khỏi Household nhưng vẫn đang được giao lịch chăm sóc.** | Thấp | Khi thành viên rời/bị xóa, tự động gỡ `assignee` về `null` trên các `CareSchedule` đang `ACTIVE` của họ và thông báo cho `OWNER`. |
| **Hiểu nhầm tính năng Health là tư vấn/chẩn đoán y khoa.** | Trung bình | Dùng thuật ngữ trung lập (*Lịch sử khám*, *Ghi chú bác sĩ*, *Thuốc theo chỉ định có sẵn*) và hiển thị banner miễn trừ trách nhiệm y tế rõ ràng. |

---

## 17. Giả định & Phương án đề xuất cho các điểm mở

1. **Quên & Đặt lại mật khẩu (Forgot/Reset Password):**
   - *Giả định:* MVP chưa tích hợp SMTP/Email thật để tránh phụ thuộc cấu hình bên ngoài.
   - *Đề xuất:* Đặt tính năng Quên/Đặt lại mật khẩu qua Email vào giai đoạn mở rộng sau MVP (hoặc nếu bạn muốn có sẵn trong MVP, có thể triển khai luồng reset token với link xuất ra console log ở môi trường dev). Đổi mật khẩu khi đã đăng nhập nằm chắc chắn trong MVP.
2. **Chuyển đổi Household đang làm việc (Active Household):**
   - *Đề xuất:* Lưu `activeHouseholdId` trong HTTP Session của User (mặc định chọn Household đầu tiên khi đăng nhập) và luôn đối chiếu lại tư cách thành viên từ DB ở mỗi request để tránh dùng session cũ sau khi bị xóa khỏi Household.
3. **Chi phí gắn với Pet hay Household:**
   - *Đề xuất:* Mỗi bản ghi `Expense` luôn gắn với `Household` và cho phép chọn `Pet` cụ thể hoặc chọn *"Chung cho tất cả thú cưng trong Household"* (`pet = null`) để xử lý thực tế các khoản mua thức ăn/cát vệ sinh dùng chung cho nhiều bé.
4. **Múi giờ (Timezone):**
   - *Đề xuất:* Thống nhất múi giờ mặc định của hệ thống là `Asia/Ho_Chi_Minh` trong MVP để đồng bộ giữa hiển thị "Hôm nay" và lịch chạy của Spring Scheduling.

---

## 18. Kế hoạch chia Phase phát triển

| Phase | Tên Phase | Mục tiêu & Sản phẩm bàn giao chính |
| :--- | :--- | :--- |
| **Phase 1** | **Business Analysis & Project Specification** *(Hiện tại)* | Hoàn thiện tài liệu đặc tả nghiệp vụ, phạm vi MVP, Business Rules, State Machines và lộ trình phát triển. |
| **Phase 2** | **System Architecture & Database Design** | Thiết kế ERD, schema MySQL chi tiết, ràng buộc khóa/unique chống trùng, cấu trúc package Modular Monolith và danh sách endpoint/view. |
| **Phase 3** | **Project Bootstrap, Security & Auth** | Khởi tạo Maven Spring Boot project, cấu hình `.gitignore`, `.env.example`, Spring Security (Session-based), đăng ký/đăng nhập/đăng xuất, hồ sơ cá nhân, đổi mật khẩu, trang Admin cơ bản và Design System nền (`@ui-ux-pro-max`). |
| **Phase 4** | **Household & Member Management** | Tạo Household, Active Household switcher, lời mời thành viên (Accept/Decline/Cancel/Expire), phân quyền `OWNER`/`MEMBER`, `HouseholdAccessGuard` và test phân quyền. |
| **Phase 5** | **Pet & Health Management** | CRUD & Archive/Restore hồ sơ thú cưng (kèm upload ảnh), hồ sơ dị ứng/bệnh nền, lịch sử khám bệnh, sổ tiêm phòng, Health Timeline và disclaimer y tế. |
| **Phase 6** | **Care Schedule, Care Logs & Reminders** | Tạo lịch chăm sóc một lần/lặp lại, phân công thành viên, ghi nhận `CareLog` bất biến & chống trùng, Spring Scheduling sinh In-App Notification chống trùng và đồng bộ khi sửa/hủy lịch. |
| **Phase 7** | **Expense Tracking & Dashboard** | Ghi nhận/lọc/thống kê chi phí theo tháng, xây dựng Dashboard tổng hợp theo Active Household. |
| **Phase 8** | **Testing, Hardening & Deployment Readiness** | Bổ sung Unit/Integration Test trọng yếu, rà soát bảo mật/validation/UX responsive, kiểm tra `@lint-and-validate`, hoàn thiện README và cấu hình sẵn sàng deploy (Render + biến môi trường). |
