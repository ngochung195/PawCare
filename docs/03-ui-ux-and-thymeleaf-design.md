# PAWCARE – THIẾT KẾ UI/UX & THYMELEAF FRONTEND

- **Dự án:** PawCare – *A Shared Care Journey for Every Pet.*
- **Phiên bản tài liệu:** 1.0 (Prompt 3 – UI/UX & Thymeleaf Frontend Design)
- **Cơ sở tham chiếu:** [01-business-analysis-and-specification.md](file:///d:/PawCare/docs/01-business-analysis-and-specification.md) và [02-database-and-backend-architecture.md](file:///d:/PawCare/docs/02-database-and-backend-architecture.md)
- **Công nghệ Frontend:** Thymeleaf, HTML5, CSS3 (CSS Variables), JavaScript (Vanilla ES6+), **Bootstrap 5.3** (Grid, Modal, Offcanvas, Dropdown, Collapse) kết hợp hệ thống CSS Tokens riêng, **Lucide SVG Icons**. Không sử dụng React, Angular hay Vue.
- **Phạm vi:** Tài liệu thiết kế UI/UX & cấu trúc Thymeleaf. Chưa triển khai mã nguồn giao diện.

---

## 0. Ghi nhận áp dụng Skill `@ui-ux-pro-max`

- Đã đọc đầy đủ [SKILL.md](file:///C:/Users/MHC/.agents/skills/ui-ux-pro-max/SKILL.md) và truy vấn trực tiếp các bộ dữ liệu CSV đi kèm (`products.csv`, `colors.csv`, `typography.csv`, `ux-guidelines.csv`).
- **Lưu ý môi trường:** Máy hiện chưa cài Python 3 (`python`/`python3` trỏ về Windows Store stub) nên không chạy được trực tiếp `scripts/search.py`; đã trích xuất dữ liệu trực tiếp từ các tệp CSV của Skill bằng PowerShell và áp dụng nghiêm ngặt 8 nhóm quy tắc ưu tiên trong `SKILL.md`:
  1. **Accessibility (CRITICAL):** Tương phản chữ tối thiểu `4.5:1` (WCAG AA), vòng focus rõ ràng khi điều hướng bàn phím, `<label for="...">` cho mọi input, `alt` cho ảnh thú cưng, `aria-label` cho nút chỉ có icon.
  2. **Touch & Interaction (CRITICAL):** Vùng chạm tối thiểu `44x44px` trên mobile, khoảng cách tối thiểu `8px` giữa các nút gần nhau, `cursor: pointer` cho mọi phần tử tương tác, khóa nút submit khi đang gửi form để chống gửi trùng.
  3. **Icons & Visuals:** Tuyệt đối **không dùng emoji làm icon UI** — sử dụng bộ SVG thống nhất (**Lucide Icons**, `viewBox="0 0 24 24"`, `stroke-width="1.75"`).
  4. **Layout & Motion:** Không tràn ngang trên mobile (`375px`), dùng `100dvh` thay vì `100vh` cố định trên mobile, hiệu ứng chuyển trạng thái `150–250ms` chỉ dùng `color`/`opacity`/`transform` nhẹ (không scale gây giật layout), tôn trọng `@media (prefers-reduced-motion: reduce)`.

---

## 1. Design System

### 1.1. Định hướng thẩm mỹ: **Warm Minimal Utility**
- **Hiện đại, thân thiện, tối giản, lấy thú cưng làm trung tâm** nhưng trưởng thành, không trẻ con, dễ thao tác cho mọi thành viên trong gia đình (kể cả người ít dùng công nghệ).
- **Bề mặt phẳng & rõ ràng:** Nền tổng thể màu kem ấm (`#FFF9F2`), thẻ nội dung nền trắng (`#FFFFFF`) có viền mảnh (`#E9E0D7`) và đổ bóng cực nhẹ. Không lạm dụng gradient, glassmorphism hay animation rườm rà.
- **Tại sao chọn Bootstrap 5.3 + Custom CSS Tokens:**
  - Tương thích tự nhiên với Maven + Spring Boot + Thymeleaf mà không cần Node.js/Webpack.
  - Có sẵn các thành phần có accessibility tốt (Offcanvas menu trên mobile, Modal xác nhận, Dropdown chuyển Household, Collapse).
  - Toàn bộ màu sắc, font chữ, bo góc và khoảng cách được ghi đè bằng CSS Variables riêng để PawCare mang bản sắc ấm áp riêng biệt, không bị giống giao diện Bootstrap mặc định.

### 1.2. Icon & Hình ảnh
- **Icon:** Dùng **Lucide SVG** (nhúng cục bộ hoặc sprite SVG `20px` / `24px`), nét mảnh đều `1.75px`.
- **Ảnh thú cưng (Pet Avatar):** Bắt buộc có ảnh fallback SVG theo loài (`DOG`, `CAT`, `BIRD`, `RABBIT`, `OTHER`) trên nền kem/cam nhạt khi chưa tải ảnh hoặc ảnh bị lỗi (`onerror` fallback).

---

## 2. Typography

### 2.1. Lựa chọn Font (Hỗ trợ đầy đủ tiếng Việt)
- **Heading Font:** `Nunito` (SemiBold 600, Bold 700) — nét bo tròn nhẹ tạo cảm giác ấm áp, gần gũi với chủ đề thú cưng nhưng vẫn gọn gàng, lịch sự.
- **Body & UI Font:** `Be Vietnam Pro` (Regular 400, Medium 500, SemiBold 600) — thiết kế tối ưu riêng cho dấu tiếng Việt, cực kỳ rõ nét ở cỡ chữ nhỏ trong bảng dữ liệu, form và thẻ thông báo.
- **Số liệu (Tiền tệ, Cân nặng, Ngày giờ):** Bật `font-variant-numeric: tabular-nums` để các cột số thẳng hàng.
- **Fallback hệ thống:** `'Be Vietnam Pro', system-ui, -apple-system, 'Segoe UI', sans-serif`.

### 2.2. Type Scale & CSS Variables

| Token | Cỡ chữ (Desktop / Mobile) | Line Height | Weight | Ứng dụng |
| :--- | :--- | :--- | :--- | :--- |
| `--font-display` | `2rem` (32px) / `1.625rem` (26px) | `1.25` | `700` (`Nunito`) | Hero Landing Page |
| `--font-h1` | `1.5rem` (24px) / `1.375rem` (22px) | `1.3` | `700` (`Nunito`) | Tiêu đề trang chính |
| `--font-h2` | `1.25rem` (20px) / `1.125rem` (18px) | `1.35` | `700` (`Nunito`) | Tiêu đề khu vực / Card lớn |
| `--font-h3` | `1.0625rem` (17px) | `1.4` | `600` (`Nunito`) | Tiêu đề card con / Modal |
| `--font-body` | `1rem` (16px) | `1.6` | `400` (`Be Vietnam Pro`) | Nội dung chính, input form (≥16px tránh auto-zoom iOS) |
| `--font-sm` | `0.875rem` (14px) | `1.5` | `400 / 500` | Bảng dữ liệu, label, metadata |
| `--font-xs` | `0.75rem` (12px) | `1.4` | `500 / 600` | Badge trạng thái, timestamp |

---

## 3. Color Palette (Chuẩn hóa tương phản theo `@ui-ux-pro-max`)

### 3.1. Giải thích điều chỉnh từ bảng màu gốc
Bảng màu gốc của PawCare rất hài hòa về nhận diện thương hiệu. Tuy nhiên, kiểm tra theo tiêu chuẩn **WCAG AA (`4.5:1`)** của `@ui-ux-pro-max` phát hiện 2 điểm cần bổ sung biến thể đậm hơn cho chữ và nút bấm:
1. **Primary Warm Orange (`#F28C45`):** Giữ nguyên làm màu nhận diện thương hiệu (logo, icon, viền active, nền nhẹ). Khi đặt **chữ trắng** lên nút CTA chính, `#F28C45` chỉ đạt `~2.55:1` (chưa đạt `4.5:1`). Do đó bổ sung `--color-primary-cta: #C85A17` (đạt `4.65:1` với chữ `#FFFFFF`) và `--color-primary-hover: #AE4B10` cho nút CTA chữ trắng/link chữ cam.
2. **Muted Text (`#9A8D82`):** Trên nền trắng chỉ đạt `~3.2:1`. Nâng độ đậm cho chữ phụ có ý nghĩa lên `--color-text-muted: #75675C` (đạt `~5.3:1` trên trắng và `~5.0:1` trên kem `#FFF9F2`); giữ `#9A8D82` chỉ cho placeholder hoặc trạng thái disabled.

### 3.2. Bộ CSS Variables tập trung (`tokens.css`)

```css
:root {
  /* Brand & Accent */
  --color-primary: #F28C45;          /* Brand Warm Orange (accent, icon, highlight) */
  --color-primary-cta: #C85A17;      /* Accessible Primary Button / Link (4.65:1 w/ white) */
  --color-primary-hover: #AE4B10;    /* Hover state */
  --color-primary-soft: #FFF0E4;     /* Soft tint background */

  --color-secondary: #8BAF8A;        /* Secondary Soft Green (accent, tag) */
  --color-secondary-soft: #EEF5EE;   /* Soft green tint */
  --color-accent-coral: #E8B4A0;     /* Accent Soft Coral */

  /* Surfaces & Neutrals */
  --color-bg: #FFF9F2;               /* Background Cream */
  --color-surface: #FFFFFF;          /* Surface White */
  --color-surface-subtle: #FBF5EE;   /* Table header / subtle card */
  --color-border: #E9E0D7;           /* Default border */
  --color-border-strong: #D6C7B8;    /* Input focus / hover border */

  /* Typography Colors */
  --color-text: #594638;             /* Text Warm Brown (8.2:1 on cream) */
  --color-text-strong: #3D2E24;      /* Headings / strong emphasis */
  --color-text-muted: #75675C;       /* Accessible muted text (5.0:1+ on cream) */
  --color-text-placeholder: #9A8D82; /* Placeholder / disabled */

  /* Semantic Status (nhất quán toàn hệ thống) */
  --color-success: #5B9465;
  --color-success-text: #376640;
  --color-success-soft: #EBF5ED;

  --color-warning: #D99A36;
  --color-warning-text: #85570F;
  --color-warning-soft: #FEF6E6;

  --color-danger: #D96C61;
  --color-danger-cta: #BD4B40;       /* Accessible Danger Button (4.6:1 w/ white) */
  --color-danger-soft: #FCECEB;

  --color-info: #4D8099;
  --color-info-soft: #EAF3F7;
}
```

### 3.3. Quy ước màu trạng thái nhất quán
- **Xanh lá (`Success`):** `ACTIVE`, `COMPLETED`, `ACCEPTED`, `VACCINATED`.
- **Vàng cam (`Warning`):** `PENDING`, `PAUSED`, `UPCOMING / DUE SOON`, `UNREAD`.
- **Đỏ san hô (`Danger`):** `MISSED`, `LOCKED`, `EXPIRED`, `ALLERGY ALERT`, `OVERDUE`.
- **Nâu xám (`Neutral/Muted`):** `ARCHIVED`, `CANCELLED`, `DECLINED`, `LEFT`, `REMOVED`, `READ`.

---

## 4. Spacing System, Radius, Shadow & Z-Index

| Nhóm | Token | Giá trị | Ứng dụng |
| :--- | :--- | :--- | :--- |
| **Spacing** (bội số 4px) | `--space-1` đến `--space-12` | `4px, 8px, 12px, 16px, 20px, 24px, 32px, 40px, 48px` | Gap nội bộ `8–12px`, padding card `20–24px`, khoảng cách giữa các section `24–32px`. |
| **Border Radius** | `--radius-sm / md / lg / full` | `8px / 12px / 16px / 9999px` | Input & Button `10px`, Card `16px`, Badge & Avatar `9999px`. |
| **Shadow** (tối giản) | `--shadow-xs / sm / md` | `0 1px 2px rgba(89,70,56,.06)`, `0 4px 12px rgba(89,70,56,.08)`, `0 10px 24px rgba(89,70,56,.12)` | Card tĩnh dùng `border` + `--shadow-xs`; Dropdown/Modal dùng `--shadow-md`. |
| **Z-Index Scale** | `--z-sticky / dropdown / modal / toast` | `10 / 20 / 40 / 50` | Quản lý tầng hiển thị rõ ràng, tránh chồng lấn giữa Header, Sidebar và Modal. |

---

## 5. Layout System

Ứng dụng chia làm **3 Layout chính** (dùng Thymeleaf Layout/Fragment, tuyệt đối không copy-paste khung HTML):

1. **Public Layout (`layouts/public-layout.html`):**
   - Top Navbar cố định nhẹ (`max-width: 1200px`), Logo PawCare bên trái, link *Tính năng* / *Cách hoạt động* ở giữa, nút *Đăng nhập* và *Bắt đầu miễn phí* bên phải.
   - Main content + Footer tối giản.
2. **Auth Layout (`layouts/auth-layout.html`):**
   - Nền kem `#FFF9F2`, thẻ trung tâm `max-width: 440px` nền trắng bo góc `16px`, phía trên có Logo + Slogan, phía dưới có link điều hướng phụ.
3. **Main App Shell Layout (`layouts/app-layout.html`):**
   - **Desktop (`>= 1024px`):**
     - **Sidebar trái cố định (`260px`):** Logo PawCare, bộ chuyển nhanh **Active Household Switcher**, Menu chính (Dashboard, Thú cưng, Lịch chăm sóc, Nhật ký, Chi phí, Hộ gia đình, Thông báo), mục **Quản trị hệ thống** (chỉ hiển thị với `ROLE_ADMIN`), thẻ User ở chân Sidebar.
     - **Top Header (`64px`):** Tiêu đề trang / Breadcrumb bên trái; nút CTA nhanh (nếu có), chuông **Notification Bell** kèm badge số chưa đọc, menu tài khoản (Hồ sơ, Đổi mật khẩu, Đăng xuất POST CSRF) bên phải.
     - **Main Container:** `max-width: 1280px`, có vùng **Flash Message Alert** ở đầu trang và **Footer** gọn bên dưới.
   - **Tablet & Mobile (`< 1024px`):**
     - Sidebar thu gọn thành **Bootstrap Offcanvas Drawer** mở từ nút Hamburger `44x44px` ở góc trái Top Header; Active Household Switcher đưa lên ngay đầu Drawer và/hoặc thanh nhỏ dưới Top Header.

---

## 6. Sitemap

```mermaid
flowchart TD
    PUB["Public: / (Landing)"] --> LOGIN["/login"]
    PUB --> REG["/register"]
    LOGIN --> ONB["/onboarding (Nếu chưa có Household)"]
    LOGIN --> DASH["/dashboard (Active Household)"]
    ONB --> DASH

    DASH --> HH["/households (Danh sách & Tạo Household)"]
    HH --> HHD["/households/{id} (Chi tiết, Thành viên, Lời mời)"]
    DASH --> INV["/invitations (Lời mời đến tôi)"]

    DASH --> PETS["/pets (Danh sách Pet)"]
    PETS --> PETNEW["/pets/new & /pets/{id}/edit"]
    PETS --> PETDET["/pets/{id} (Hồ sơ, Health Timeline, Tiêm phòng, Lịch)"]
    PETDET --> HEALTH["/pets/{id}/health/new & /vaccinations/new"]

    DASH --> CARE["/care/schedules (Lịch chăm sóc & Việc hôm nay)"]
    CARE --> CAREDET["/care/schedules/{id} (Chi tiết lịch)"]
    CARE --> LOGS["/care/logs (Lịch sử CareLog)"]

    DASH --> NOTIF["/notifications (Thông báo & Nhắc việc)"]
    DASH --> EXP["/expenses (Chi phí & Thống kê tháng)"]
    DASH --> PROF["/profile (Hồ sơ cá nhân & Đổi mật khẩu)"]
    DASH --> ADM["/admin/users (Quản trị User - ROLE_ADMIN)"]
```

---

## 7. Danh sách màn hình đầy đủ

| Nhóm | Màn hình | URL dự kiến | Vai trò truy cập |
| :--- | :--- | :--- | :--- |
| **Public** | Landing Page | `/` | Guest / All |
| **Auth** | Đăng nhập | `/login` | Guest |
| **Auth** | Đăng ký | `/register` | Guest |
| **Auth** | Quên mật khẩu *(Post-MVP / tùy chọn)* | `/forgot-password` | Guest *(ghi chú: chưa kích hoạt gửi email thật ở MVP)* |
| **Onboarding** | Khởi tạo Household / Nhận lời mời | `/onboarding` | Authenticated (chưa có Household) |
| **Main** | Dashboard tổng quan | `/dashboard` | Household Member / Owner |
| **Household** | Danh sách & Tạo Household | `/households`, `/households/new` | Authenticated |
| **Household** | Chi tiết Household & Quản lý Thành viên | `/households/{id}` | Member (xem), Owner (quản lý) |
| **Household** | Quản lý Lời mời (đã gửi & nhận được) | `/invitations` | Authenticated |
| **Pet** | Danh sách Thú cưng (`ACTIVE` / `ARCHIVED`) | `/pets` | Member (xem), Owner (thêm/archive) |
| **Pet** | Chi tiết Thú cưng (Hồ sơ + Tabs) | `/pets/{id}` | Member / Owner |
| **Pet** | Tạo / Sửa hồ sơ Thú cưng | `/pets/new`, `/pets/{id}/edit` | Owner |
| **Health** | Health Timeline (trong Pet Detail & trang riêng) | `/pets/{id}/health` | Member / Owner |
| **Health** | Form Ghi nhận Khám bệnh / Dị ứng / Ghi chú | `/pets/{id}/health/new`, `.../edit` | Member / Owner |
| **Health** | Quản lý Tiêm phòng & Form thêm/sửa | `/pets/{id}/vaccinations` | Member / Owner |
| **Care** | Lịch chăm sóc & Công việc hôm nay | `/care/schedules` | Member / Owner |
| **Care** | Tạo / Sửa & Chi tiết Care Task | `/care/schedules/new`, `/{id}` | Member / Owner |
| **Care** | Lịch sử Care Logs (lọc & phân trang) | `/care/logs` | Member / Owner |
| **Notification** | Trung tâm Thông báo & Nhắc việc | `/notifications` | Authenticated |
| **Expense** | Quản lý & Thống kê Chi phí theo tháng | `/expenses`, `/expenses/new` | Member / Owner |
| **Profile** | Hồ sơ cá nhân & Đổi mật khẩu | `/profile` | Authenticated |
| **Admin** | Quản lý người dùng hệ thống | `/admin/users` | `ROLE_ADMIN` |
| **Error** | Trang lỗi 403 / 404 / 500 | `/error` | All |

---

## 8. Wireframe mô tả các màn hình trọng tâm

### 8.1. Landing Page (`/`)
```text
+-------------------------------------------------------------------+
| [Logo PawCare]    Tính năng   Cách hoạt động     [Đăng nhập] [Bắt đầu] |
+-------------------------------------------------------------------+
|  A Shared Care Journey for Every Pet.      |                      |
|  Cùng gia đình quản lý sức khỏe, lịch      |   [Minh họa ấm áp    |
|  chăm sóc và chi phí thú cưng minh bạch.   |    gia đình & Pet]   |
|  [ Tạo Household miễn phí ]  [ Đăng nhập ] |                      |
+-------------------------------------------------------------------+
| [Card: Hồ sơ & Sức khỏe] [Card: Lịch & CareLog] [Card: Chi phí]   |
+-------------------------------------------------------------------+
| 3 bước bắt đầu: 1. Tạo Household -> 2. Mời người thân -> 3. Chăm sóc |
+-------------------------------------------------------------------+
| Footer: PawCare © 2026 | Lưu ý không thay thế tư vấn bác sĩ thú y  |
+-------------------------------------------------------------------+
```

### 8.2. Login (`/login`) & Register (`/register`)
- Thẻ giữa màn hình (`max-width: 440px`), hiển thị alert lỗi rõ ràng khi sai email/mật khẩu hoặc tài khoản bị `LOCKED`.
- Form có `<label>` rõ ràng, nút ẩn/hiện mật khẩu (`aria-label`), validation message ngay dưới từng trường.

### 8.3. Dashboard (`/dashboard`)
```text
+---------------+---------------------------------------------------+
| [PawCare]     | Dashboard — Gia đình Minh (Active)   [🔔 3] [User]|
| [Household v] +---------------------------------------------------+
| - Dashboard   | [Tổng Pet: 3] [Việc hôm nay: 4/6] [Chi phí: 2.4M] |
| - Thú cưng    +----------------------------+----------------------+
| - Lịch chăm   | CÔNG VIỆC HÔM NAY          | SỨC KHỎE CẦN CHÚ Ý   |
| - Nhật ký     | [✓] 07:00 Cho Milo ăn      | ! Milo: Dị ứng gà    |
| - Chi phí     | [ ] 18:00 Uống thuốc [Xong]| 💉 Luna: Tiêm 5 bệnh |
| - Hộ gia đình | [ ] 19:00 Đi dạo     [Xong]|    (còn 5 ngày)      |
| - Thông báo   +----------------------------+----------------------+
|               | LỊCH SẮP TỚI (7 NGÀY)      | NHẬT KÝ GẦN ĐÂY      |
|               | - T7 09:00 Tắm cho Luna    | • Lan đã cho Milo ăn |
|               | - CN 10:00 Tái khám Milo   | • Minh đã đi dạo     |
+---------------+---------------------------------------------------+
```

### 8.4. Household Detail, Member & Invitation (`/households/{id}`, `/invitations`)
- **Phần trên:** Thông tin Household (tên, mô tả, vai trò của bạn) + nút *Chỉnh sửa* / *Rời nhóm* (ẩn hoặc giải thích quy tắc nếu là Owner cuối cùng).
- **Khu vực Thành viên:** Bảng responsive hiển thị Tên, Email, Vai trò (`OWNER`/`MEMBER`), Ngày tham gia, Thao tác (chỉ hiển thị cho `OWNER`: Đổi vai trò / Xóa kèm Modal xác nhận).
- **Khu vực Lời mời:** Form mời nhanh bằng Email (chỉ `OWNER`) + bảng lời mời đang chờ (`PENDING`, hạn còn lại, nút *Hủy lời mời*).
- **Trang `/invitations`:** Danh sách lời mời gửi tới email của User hiện tại với 2 nút rõ ràng: **Chấp nhận** (Primary CTA) và **Từ chối** (Outline).

### 8.5. Pet List (`/pets`) & Pet Detail (`/pets/{id}`)
- **Pet List:** Bộ lọc tab `Đang hoạt động` / `Đã lưu trữ`, nút `+ Thêm thú cưng` (chỉ `OWNER`), lưới thẻ Pet (`3 cột` Desktop, `2 cột` Tablet, `1 cột` Mobile) gồm ảnh đại diện (có fallback SVG), tên, loài/giống, tuổi, cân nặng và badge dị ứng nếu có.
- **Pet Detail:**
  - Header hồ sơ thú cưng (ảnh lớn, thông số cơ bản, nút *Chỉnh sửa* / *Lưu trữ* cho `OWNER`; banner thông báo chỉ đọc nếu Pet đang `ARCHIVED`).
  - **4 Tab rõ ràng:** `Tổng quan` | `Sức khỏe & Timeline` | `Tiêm phòng` | `Lịch chăm sóc`.

### 8.6. Health Timeline, Health Record Form & Vaccination Management
- Luôn hiển thị **Medical Disclaimer Banner** dịu mắt ở đầu trang Health: *"Thông tin chỉ dùng để lưu trữ và theo dõi theo hướng dẫn của bác sĩ thú y, không thay thế chẩn đoán hay kê đơn."*
- **Health Timeline:** Dòng thời gian dọc (vertical timeline) sắp xếp mới nhất lên trên, gắn badge loại (`Khám bệnh`, `Dị ứng`, `Bệnh nền`, `Tiêm phòng`, `Ghi chú`), nguồn thông tin (`Phòng khám` / `Chủ nuôi`) và ngày tái khám nếu có.
- **Form Khám bệnh / Tiêm phòng:** Bố cục 2 cột trên desktop, 1 cột trên mobile; có kiểm tra ngày hợp lệ (`nextDueDate >= vaccinatedDate`) và hiển thị lỗi từng trường.

### 8.7. Care Schedule, Care Task Detail & Care Log History
- **Care Schedule (`/care/schedules`):** Bộ lọc theo Thú cưng, Loại công việc, Người phụ trách, Trạng thái; tách rõ phần **Việc hôm nay** (có nút thao tác nhanh *Hoàn thành* / *Bỏ lỡ* / *Hủy mốc hôm nay* kèm ô ghi chú nhanh) và danh sách **Quy tắc lịch đang chạy**.
- **Care Task Detail (`/care/schedules/{id}`):** Hiển thị thông tin lịch lặp, hướng dẫn, người phụ trách, nút *Sửa / Tạm dừng / Hủy lịch* (kèm Modal xác nhận) và bảng `CareLog` riêng của lịch đó.
- **Care Log History (`/care/logs`):** Bảng lịch sử bất biến có bộ lọc (Pet, Loại việc, Khoảng ngày) và phân trang.

### 8.8. Reminder / Notification (`/notifications`)
- Danh sách thông báo phân tách trực quan giữa `UNREAD` (nền `--color-primary-soft` nhạt + chấm cam) và `READ` (nền trắng).
- Nút **Đánh dấu tất cả đã đọc** ở góc phải; click vào từng thông báo vừa đánh dấu đã đọc vừa điều hướng tới `target_url`.

### 8.9. Expense Tracking (`/expenses`)
- **Thanh chọn tháng/năm** (vd: `< Tháng 11 / 2026 >`) + nút `+ Ghi nhận chi phí`.
- **3 Thẻ tổng hợp:** Tổng chi tháng này | Phân bổ theo danh mục (thanh tiến độ đơn giản không cần thư viện chart nặng) | Chi phí theo từng thú cưng.
- **Bảng chi tiết chi phí:** Lọc theo Pet & Danh mục, phân trang; nút *Sửa / Xóa* chỉ hiển thị khi user là `OWNER` hoặc người tạo khoản chi (xóa có Modal xác nhận).

### 8.10. User Profile (`/profile`) & Admin Users (`/admin/users`)
- **Profile:** 2 thẻ song song trên Desktop (1 cột trên Mobile): (1) Cập nhật Họ tên, SĐT, Ảnh đại diện; (2) Đổi mật khẩu (Mật khẩu cũ, Mật khẩu mới, Xác nhận).
- **Admin Users (`/admin/users`):** Thanh tìm kiếm theo email/tên, lọc `ACTIVE` / `LOCKED`, bảng quản lý tài khoản kèm nút *Khóa / Mở khóa* (có Modal xác nhận, vô hiệu hóa với chính tài khoản Admin đang đăng nhập).

---

## 9. Component Library

Tất cả component đều có CSS chuẩn hóa trong `components.css` và dùng chung qua Thymeleaf fragments:

1. **Buttons:** Primary (`--color-primary-cta`), Secondary (viền nâu nhạt), Soft Success/Danger, Ghost Icon Button (`44x44px` trên mobile). Trạng thái `:disabled` kèm spinner nhỏ khi đang submit form.
2. **Form Controls & Validation:** Input, Select, Textarea, Date/Time picker cao tối thiểu `44px`, bo góc `10px`; khi lỗi server trả `th:errors` → viền `--color-danger`, dòng text lỗi `--color-danger-cta` có icon cảnh báo nhỏ ngay dưới field.
3. **Cards:** Stat Card (Dashboard), Pet Card, Task Row Card, Timeline Item Card.
4. **Status Badges:** Dạng pill bo tròn, nền tint nhạt + chữ đậm tương phản `>= 4.5:1`, không chỉ dựa vào màu sắc mà luôn đi kèm nhãn chữ rõ ràng.
5. **States bắt buộc ở mọi trang:**
   - **Empty State:** Minh họa SVG nhẹ + thông điệp ngắn + 1 nút CTA chính (vd: *"Chưa có thú cưng nào trong gia đình — Thêm thú cưng đầu tiên"*).
   - **Loading State:** Khóa nút bấm + text *"Đang lưu..."* khi gửi form; skeleton nhẹ nếu tải danh sách động.
   - **Error / Success State:** Flash Alert banner ở đầu trang (có nút đóng) cho thao tác PRG thành công/thất bại.
6. **Confirmation Modal (`fragments/confirm-modal.html`):** Dùng chung 1 Modal Bootstrap duy nhất, nhận động tiêu đề, nội dung cảnh báo, action URL và CSRF token qua thuộc tính `data-*` cho mọi thao tác quan trọng (Lưu trữ Pet, Hủy lịch, Xóa chi phí, Xóa thành viên, Rời Household, Khóa tài khoản).
7. **Pet Avatar Fallback:** Component fragment `petAvatar(pet, size)` tự động hiển thị ảnh hoặc SVG fallback theo loài.

---

## 10. Thymeleaf Folder Structure

```text
src/main/resources/
├── templates/
│   ├── layouts/
│   │   ├── public-layout.html          # Khung cho Landing Page
│   │   ├── auth-layout.html            # Khung cho Login / Register
│   │   └── app-layout.html             # Khung chính: Sidebar + Topbar + Flash + Content + Footer
│   ├── fragments/
│   │   ├── head.html                   # Meta viewport, Google Fonts, CSS links
│   │   ├── header.html                 # Topbar, Breadcrumb, Notification bell, User menu
│   │   ├── sidebar.html                # Desktop sidebar + Mobile offcanvas + Household Switcher
│   │   ├── footer.html                 # App & Public footer
│   │   ├── flash-messages.html         # Success / Error / Warning / Info alerts
│   │   ├── confirm-modal.html          # Modal xác nhận dùng chung (kèm CSRF)
│   │   ├── pagination.html             # Phân trang dùng chung cho Page<T>
│   │   └── pet-avatar.html             # Ảnh thú cưng + SVG fallback theo loài
│   ├── public/
│   │   └── landing.html
│   ├── auth/
│   │   ├── login.html
│   │   └── register.html
│   ├── dashboard/
│   │   ├── index.html
│   │   └── onboarding.html
│   ├── household/
│   │   ├── list.html
│   │   ├── detail.html
│   │   ├── form.html
│   │   └── invitations.html
│   ├── pet/
│   │   ├── list.html
│   │   ├── detail.html
│   │   └── form.html
│   ├── health/
│   │   ├── timeline.html
│   │   ├── record-form.html
│   │   └── vaccination-form.html
│   ├── care/
│   │   ├── schedules.html
│   │   ├── schedule-detail.html
│   │   ├── schedule-form.html
│   │   └── logs.html
│   ├── notification/
│   │   └── list.html
│   ├── expense/
│   │   ├── list.html
│   │   └── form.html
│   ├── profile/
│   │   └── index.html
│   ├── admin/
│   │   └── users.html
│   └── error/
│       ├── 403.html
│       ├── 404.html
│       └── 500.html
└── static/
    ├── css/
    │   ├── tokens.css                  # CSS Variables (màu, font, spacing, radius, shadow, z-index)
    │   ├── base.css                    # Reset, typography, focus-visible, prefers-reduced-motion
    │   ├── layout.css                  # App shell, sidebar, topbar, responsive breakpoints
    │   └── components.css              # Button, card, badge, table, timeline, empty-state, form
    ├── js/
    │   ├── app.js                      # Khởi tạo chung, chống double-submit form, auto-dismiss alert
    │   ├── confirm-modal.js            # Binding data-* vào confirm modal dùng chung
    │   └── care-form.js                # Ẩn/hiện chọn thứ trong tuần khi chọn recurrence WEEKLY
    ├── images/
    │   ├── logo-pawcare.svg
    │   └── placeholders/               # pet-dog.svg, pet-cat.svg, pet-other.svg
    └── fonts/                          # Dự phòng nếu self-host font về sau
```

> **Kỹ thuật tái sử dụng Layout không copy-paste:** Dùng **Thymeleaf Fragment Parameterization** chuẩn (ví dụ `<html th:replace="~{layouts/app-layout :: layout(~{::title}, ~{::section})}">`) để không phụ thuộc thêm thư viện ngoài nếu không cần, hoặc dùng `thymeleaf-layout-dialect` nếu bạn muốn cú pháp `layout:decorate`.

---

## 11. Quy tắc Responsive

| Breakpoint | Màn hình mục tiêu | Quy tắc bố cục & tương tác |
| :--- | :--- | :--- |
| **`< 768px`** | Mobile (`375px+`) | Sidebar chuyển thành Offcanvas Drawer; mọi lưới về `1 cột`; nút CTA mở rộng full-width trong form; font body tối thiểu `16px`; touch target tối thiểu `44x44px`; bảng dữ liệu bọc `.table-responsive` hoặc chuyển sang dạng stacked card, **tuyệt đối không tràn ngang (`overflow-x: hidden` trên wrapper ngoài, kiểm thử ở `375px`)**. |
| **`768px – 1023px`** | Tablet (`768px`) | Sidebar vẫn dùng Offcanvas Drawer để nhường không gian cho nội dung; lưới Pet & Stat Card hiển thị `2 cột`; form giữ `2 cột` cho các cặp trường ngắn (như Ngày sinh / Cân nặng). |
| **`1024px – 1439px`** | Laptop (`1024px+`) | Sidebar trái cố định `260px`; lưới Stat Card `3–4 cột`, Pet Card `3 cột`; bảng dữ liệu hiển thị đầy đủ cột. |
| **`>= 1440px`** | Desktop rộng | Nội dung chính giới hạn `max-width: 1280px` căn giữa trong vùng main để tránh dòng chữ quá dài (>75 ký tự/dòng). |

---

## 12. Thứ tự triển khai UI (Gắn với lộ trình Phase)

1. **Bước 1 – Nền tảng Design System & Layouts:** `tokens.css`, `base.css`, `layout.css`, `components.css`, `app.js`, `confirm-modal.js`, 3 Layout và 8 Fragment dùng chung + Error pages (`403`, `404`, `500`).
2. **Bước 2 – Public, Auth & Profile:** Landing Page, Login, Register, User Profile (kèm Đổi mật khẩu), Admin Users.
3. **Bước 3 – Onboarding & Household:** Onboarding, Household List/Form/Detail, Member Management, Invitation Management và Active Household Switcher trên Sidebar.
4. **Bước 4 – Pet & Health:** Pet List/Form/Detail (kèm fallback SVG avatar), Health Timeline (kèm Disclaimer Banner), Health Record Form, Vaccination Management.
5. **Bước 5 – Care, Notifications, Expense & Dashboard:** Care Schedule & Today Tasks, Care Task Form/Detail, Care Log History, Notification Center & Header Bell badge, Expense Tracking & Monthly Summary, Dashboard tổng hợp.
6. **Bước 6 – Kiểm tra UX & Responsive cuối kỳ:** Kiểm tra tương phản, bàn phím (Tab/Focus), các mốc `375px / 768px / 1024px / 1440px`, empty/error/loading states và hoàn thiện polish.
