# PAWCARE – THIẾT KẾ WEB CONTROLLER, SECURITY & TÍCH HỢP HỆ THỐNG

- **Dự án:** PawCare – *A Shared Care Journey for Every Pet.*
- **Phiên bản tài liệu:** 1.0 (Prompt 4 – Web Controller, Security & Integration Design)
- **Cơ sở tham chiếu:**
  - [01-business-analysis-and-specification.md](file:///d:/PawCare/docs/01-business-analysis-and-specification.md)
  - [02-database-and-backend-architecture.md](file:///d:/PawCare/docs/02-database-and-backend-architecture.md)
  - [03-ui-ux-and-thymeleaf-design.md](file:///d:/PawCare/docs/03-ui-ux-and-thymeleaf-design.md)
- **Phạm vi:** Thiết kế tích hợp Spring MVC (`@Controller`), Thymeleaf, Spring Security (Session-based), Resource-level Authorization, Validation, Spring Scheduling và Environment Configuration. Chưa triển khai mã nguồn.

---

## 1. Controller Design

### 1.1. Phân biệt `@Controller` và `@RestController`

| Tiêu chí | Web Controller (`@Controller`) — **Chủ đạo** | REST Controller (`@RestController`) — **Tối giản** |
| :--- | :--- | :--- |
| **Vai trò** | Xử lý toàn bộ màn hình và nghiệp vụ của PawCare (Auth, Dashboard, Household, Pet, Health, Care, Expense, Profile, Admin). | Chỉ dùng khi thực sự cần cập nhật cục bộ không reload trang (AJAX). |
| **Phản hồi** | Tên Thymeleaf view (`"pet/list"`) hoặc `redirect:/...` theo mẫu **PRG (Post/Redirect/Get)**. | JSON (`ResponseEntity<Dto>`). |
| **Truyền dữ liệu** | `Model` (khi render) và `RedirectAttributes.addFlashAttribute(...)` (sau redirect). | DTO phản hồi nhỏ gọn, không trả Entity. |
| **Phạm vi MVP** | 100% luồng nghiệp vụ hoạt động đầy đủ chỉ với `@Controller` + Thymeleaf. | Không bắt buộc trong MVP; chỉ cân nhắc tối đa 1 endpoint nhỏ (`GET /api/notifications/unread-count`) nếu cần làm mới badge chuông định kỳ. |

### 1.2. Danh sách Web Controllers & Routes

| Controller | Prefix / Routes chính | Trách nhiệm |
| :--- | :--- | :--- |
| `PublicController` | `GET /` | Hiển thị Landing Page (nếu đã đăng nhập có thể hiển thị nút "Vào Dashboard"). |
| `AuthController` | `GET/POST /register`, `GET /login` | Hiển thị form và xử lý đăng ký; trang đăng nhập (POST `/login` & POST `/logout` do Spring Security xử lý). |
| `ProfileController` | `GET /profile`, `POST /profile`, `POST /profile/password` | Cập nhật thông tin cá nhân, avatar và đổi mật khẩu. |
| `AdminUserController` | `GET /admin/users`, `POST /admin/users/{id}/lock`, `POST /admin/users/{id}/unlock` | Quản lý danh sách user, khóa/mở khóa tài khoản (`ROLE_ADMIN`). |
| `DashboardController` | `GET /onboarding`, `GET /dashboard` | Điều hướng onboarding nếu chưa có Household; tổng hợp dữ liệu Active Household. |
| `HouseholdController` | `GET/POST /households`, `GET /households/{id}`, `POST /households/{id}/switch`, `POST /households/{id}/edit`, `POST /households/{id}/members/{memberId}/role`, `POST /households/{id}/members/{memberId}/remove`, `POST /households/{id}/leave` | Tạo, xem, sửa, chuyển Active Household và quản lý thành viên. |
| `InvitationController` | `GET /invitations`, `POST /households/{id}/invitations`, `POST /invitations/{id}/accept`, `POST /invitations/{id}/decline`, `POST /invitations/{id}/cancel` | Gửi, hủy và phản hồi lời mời tham gia Household. |
| `PetController` | `GET /pets`, `GET/POST /pets/new`, `GET /pets/{id}`, `GET/POST /pets/{id}/edit`, `POST /pets/{id}/archive`, `POST /pets/{id}/restore` | Quản lý hồ sơ thú cưng trong Active Household. |
| `HealthController` | `GET /pets/{petId}/health`, `GET/POST /pets/{petId}/health/new`, `GET/POST /pets/{petId}/health/{id}/edit`, `POST /pets/{petId}/health/{id}/delete`, `GET/POST /pets/{petId}/vaccinations/new`, `POST /pets/{petId}/vaccinations/{id}/delete` | Quản lý Health Timeline, bản ghi khám bệnh/dị ứng và sổ tiêm phòng. |
| `CareTaskController` | `GET /care/schedules`, `GET/POST /care/schedules/new`, `GET /care/schedules/{id}`, `GET/POST /care/schedules/{id}/edit`, `POST /care/schedules/{id}/pause`, `POST /care/schedules/{id}/resume`, `POST /care/schedules/{id}/cancel` | Quản lý lịch chăm sóc một lần & lặp lại và danh sách việc hôm nay. |
| `CareLogController` | `GET /care/logs`, `POST /care/schedules/{taskId}/logs` | Ghi nhận kết quả thực hiện (`COMPLETED`/`MISSED`/`CANCELLED`) và xem lịch sử bất biến. |
| `NotificationController` | `GET /notifications`, `POST /notifications/{id}/read`, `POST /notifications/read-all` | Xem thông báo, đánh dấu đã đọc và điều hướng tới `targetUrl`. |
| `ExpenseController` | `GET /expenses`, `GET/POST /expenses/new`, `GET/POST /expenses/{id}/edit`, `POST /expenses/{id}/delete` | Ghi nhận, lọc, sửa, xóa mềm và thống kê chi phí theo tháng. |

### 1.3. Global Model Attributes (`@ControllerAdvice`)
Một class `AppShellModelAdvice` (chỉ áp dụng cho các Controller trong App Shell, bỏ qua trang Public/Error) tự động nạp vào `Model` khi User đã đăng nhập:
- `currentUser` (DTO tóm tắt: id, fullName, avatarUrl, systemRole)
- `activeHousehold` & `userHouseholds` (từ `ActiveHouseholdResolver`)
- `activeHouseholdRole` (`OWNER` / `MEMBER`)
- `unreadNotificationCount` (số badge chuông thông báo)
- `pendingInvitationCount` (hiển thị badge mục Lời mời)

---

## 2. Security Configuration Design (Spring Security)

### 2.1. Thành phần cốt lõi
- **Authentication:** Session-based (`HttpSession`), `CustomUserDetailsService` tải `User` theo email chuẩn hóa (lowercase), trả về `CustomUserDetails` chứa `userId`, `email`, `passwordHash`, `role` (`ROLE_USER`/`ROLE_ADMIN`), `status`.
- **Password Hashing:** `BCryptPasswordEncoder` (strength mặc định 10). Tuyệt đối không lưu hay log plain-text password.
- **Account Lock Check:** `CustomUserDetails.isAccountNonLocked()` trả về `user.getStatus() == UserStatus.ACTIVE`.
- **Form Login:**
  - `loginPage("/login")`, `loginProcessingUrl("/login")`, `usernameParameter("email")`, `passwordParameter("password")`.
  - Thành công → `defaultSuccessUrl("/dashboard", false)` (nếu chưa có Household, `DashboardController` chuyển hướng `/onboarding`).
  - Thất bại (`AuthenticationFailureHandler`):
    - Nếu `LockedException` → redirect `/login?locked=true` (báo tài khoản đang bị khóa).
    - Các lỗi sai email/mật khẩu khác → redirect `/login?error=true` với thông báo chung *"Email hoặc mật khẩu không chính xác"* (không tiết lộ email có tồn tại hay không).
- **Logout:**
  - `POST /logout` (bắt buộc kèm CSRF token), `invalidateHttpSession(true)`, `clearAuthentication(true)`, `deleteCookies("JSESSIONID")`, redirect `/login?logout=true`.
- **Session Management:**
  - `sessionFixation().migrateSession()` chống Session Fixation.
  - Cookie `JSESSIONID` cấu hình `http-only: true`, `same-site: lax`, `secure: true` (trên profile `prod`).
- **CSRF Protection:**
  - Bật mặc định toàn hệ thống. Thymeleaf tự động chèn `<input type="hidden" name="_csrf" ...>` cho mọi form dùng `th:action`. Các form trong `confirm-modal` dùng chung cũng đọc và gửi kèm `_csrf`.
- **Route Authorization (`SecurityFilterChain`):**
  - `permitAll()`: `/`, `/login`, `/register`, `/css/**`, `/js/**`, `/images/**`, `/fonts/**`, `/error/**`.
  - `hasRole("ADMIN")`: `/admin/**`.
  - `authenticated()`: toàn bộ các đường dẫn nghiệp vụ còn lại (`anyRequest().authenticated()`).
- **Access Denied Handling:** `accessDeniedHandler` chuyển hướng/forward tới trang `error/403` thân thiện.

---

## 3. Resource-level Authorization & Authorization Matrix

### 3.1. Cơ chế bảo vệ bắt buộc (`ActiveHouseholdResolver` + `HouseholdAccessGuard`)
1. **Không tin tưởng `householdId` hay `petId` từ URL/Form:**
   - Khi người dùng truy cập `/pets/99/edit`, `PetService` luôn tải `Pet(99)` → lấy `pet.getHousehold().getId()` → gọi `householdAccessGuard.requireOwner(currentUserId, pet.getHousehold().getId())` (hoặc `requireMember(...)`).
   - Nếu `currentUserId` không phải thành viên `ACTIVE` của Household sở hữu `Pet(99)` → ném `AccessDeniedHouseholdException` (HTTP 403).
2. **Xác thực lại Session cho thành viên bị xóa:**
   - Dù `activeHouseholdId` vẫn nằm trong `HttpSession`, `ActiveHouseholdResolver` **luôn đối chiếu lại bảng `household_members` (`status = 'ACTIVE'`)** ở mỗi request. Nếu user vừa bị Owner xóa khỏi Household → lập tức gỡ `activeHouseholdId` khỏi session, chuyển sang Household hợp lệ khác (hoặc `/onboarding`) và chặn thao tác cũ bằng 403.
3. **Tách biệt `ROLE_ADMIN` với Household Role:**
   - `HouseholdAccessGuard` **không có ngoại lệ bypass cho `ROLE_ADMIN`**. Admin chỉ truy cập được dữ liệu Household nếu chính tài khoản đó cũng là `HouseholdMember(ACTIVE)` của Household đó.

### 3.2. Authorization Matrix

| Tài nguyên | Thao tác | Guest | USER (ngoài HH) | HH MEMBER | HH OWNER | ADMIN (ngoài HH) |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **Auth / Profile** | Đăng ký / Đăng nhập | ✅ | — | — | — | — |
| **Auth / Profile** | Sửa Profile / Đổi mật khẩu của mình | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Admin Users** | Xem danh sách / Khóa / Mở khóa User | ❌ | ❌ | ❌ | ❌ | ✅ *(trừ tự khóa mình)* |
| **Household** | Tạo Household mới | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Household** | Xem chi tiết / Chuyển Active HH | ❌ | ❌ | ✅ | ✅ | ❌ |
| **Household** | Sửa tên, mô tả / Lưu trữ HH | ❌ | ❌ | ❌ | ✅ | ❌ |
| **HH Member** | Xem danh sách thành viên | ❌ | ❌ | ✅ | ✅ | ❌ |
| **HH Member** | Đổi vai trò / Xóa thành viên | ❌ | ❌ | ❌ | ✅ *(bảo vệ Owner cuối)* | ❌ |
| **HH Member** | Tự rời Household | ❌ | ❌ | ✅ | ✅ *(nếu còn Owner khác)* | ❌ |
| **Invitation** | Gửi / Hủy lời mời của HH | ❌ | ❌ | ❌ | ✅ | ❌ |
| **Invitation** | Chấp nhận / Từ chối lời mời gửi cho email mình | ❌ | ✅ *(đúng email)* | ✅ *(đúng email)* | ✅ *(đúng email)* | ✅ *(đúng email)* |
| **Pet** | Xem danh sách / Chi tiết Pet | ❌ | ❌ | ✅ | ✅ | ❌ |
| **Pet** | Thêm / Sửa / Lưu trữ / Khôi phục Pet | ❌ | ❌ | ❌ | ✅ | ❌ |
| **Health & Vaccination** | Xem Timeline / Thêm / Sửa / Xóa *(Pet ACTIVE)* | ❌ | ❌ | ✅ | ✅ | ❌ |
| **CareTask** | Xem / Tạo / Sửa / Tạm dừng / Hủy *(Pet ACTIVE)* | ❌ | ❌ | ✅ | ✅ | ❌ |
| **CareLog** | Xem lịch sử / Đánh dấu Hoàn thành, Bỏ lỡ, Hủy mốc | ❌ | ❌ | ✅ | ✅ | ❌ |
| **Notification** | Xem / Đánh dấu đã đọc *(của chính mình)* | ❌ | ✅ | ✅ | ✅ | ✅ |
| **Expense** | Xem / Thống kê / Ghi nhận mới | ❌ | ❌ | ✅ | ✅ | ❌ |
| **Expense** | Sửa / Xóa mềm chi phí | ❌ | ❌ | ✅ *(chỉ bản ghi tự tạo)* | ✅ *(mọi bản ghi trong HH)* | ❌ |
| **Dashboard** | Xem Dashboard Active HH | ❌ | ❌ *(→ Onboarding)* | ✅ | ✅ | ❌ *(→ Onboarding)* |

---

## 4. Form và Validation Design

1. **Nguyên tắc Form Object:** Mọi form POST dùng DTO riêng (`RegisterForm`, `PetForm`, `HealthRecordForm`, `VaccinationForm`, `CareTaskForm`, `CareLogActionForm`, `ExpenseForm`, `InviteMemberForm`). Không bind trực tiếp JPA Entity.
2. **Jakarta Validation (Field-level & Cross-field):**
   - Field-level: `@NotBlank`, `@NotNull`, `@Email`, `@Size`, `@Positive`, `@DecimalMin("0.01")`, `@PastOrPresent`.
   - Cross-field (Custom Constraint Annotation):
     - `@ValidDateRange`: kiểm tra `endDate == null || !endDate.isBefore(startDate)` (CareTask) và `nextDueDate == null || !nextDueDate.isBefore(vaccinatedDate)` (Vaccination).
     - `@PasswordConfirmed`: kiểm tra `confirmPassword.equals(password)` (Register / ChangePassword).
   - File Upload Validator: kiểm tra MIME type thực tế (`image/jpeg`, `image/png`, `image/webp`) và kích thước `<= 2MB`.
3. **Thymeleaf Binding & Giữ trạng thái khi lỗi:**
   - Controller nhận `@Valid @ModelAttribute("form") XxxForm form, BindingResult bindingResult`.
   - Nếu `bindingResult.hasErrors()`: **không redirect**, nạp lại các danh sách dropdown cần thiết (danh sách Pet, thành viên, enum) vào `Model` và trả lại đúng template form.
   - Trên HTML: hiển thị lỗi cạnh từng trường bằng `th:if="${#fields.hasErrors('field')}"` + `th:errors="*{field}"` và thêm class `is-invalid`.
4. **Phân biệt lỗi Validation vs Lỗi nghiệp vụ:**
   - Lỗi dữ liệu đầu vào → hiển thị inline tại trường bị lỗi.
   - Lỗi nghiệp vụ (vd: email đã tồn tại, không thể hạ quyền Owner cuối, mốc công việc đã có người hoàn thành) → bắt `BusinessRuleException`, có thể gắn vào `bindingResult.reject(...)` (trên form) hoặc `RedirectAttributes.addFlashAttribute("errorMessage", ex.getMessage())` (với thao tác nút bấm).

---

## 5. Chi tiết 12 Luồng nghiệp vụ (Controller → DB → Response)

1. **Đăng ký & Đăng nhập:**
   - *Đăng ký:* `AuthController.register(@Valid RegisterForm)` → kiểm tra `BindingResult` → `AuthService.register` (`@Transactional`) kiểm tra `UserRepository.existsByEmailIgnoreCase`, băm mật khẩu BCrypt, lưu `User(USER, ACTIVE)` → redirect `/login?registered=true`.
   - *Đăng nhập:* Spring Security `UsernamePasswordAuthenticationFilter` → `CustomUserDetailsService` đọc `UserRepository.findByEmailIgnoreCase` → kiểm tra BCrypt & `status == ACTIVE` → tạo `HttpSession` → redirect `/dashboard`.
2. **Tạo Household:**
   - `HouseholdController.create(@Valid HouseholdForm)` → `BindingResult` → `HouseholdService.createHousehold` (`@Transactional`) lưu `Household(ACTIVE)` + lưu `HouseholdMember(OWNER, ACTIVE)` vào DB → cập nhật `activeHouseholdId` trong `HttpSession` → redirect `/dashboard` kèm flash success.
3. **Mời thành viên:**
   - `InvitationController.invite(householdId, @Valid InviteMemberForm)` → `BindingResult` → `InvitationService.sendInvitation` (`@Transactional`) gọi `guard.requireOwner`, kiểm tra email chưa là member `ACTIVE` và chưa có lời mời `PENDING` còn hạn → sinh `token` UUID, lưu `HouseholdInvitation(PENDING, expiresAt = +7d)`; nếu email đã có `User`, tạo `Notification(HOUSEHOLD_INVITATION)` → redirect `/households/{id}` kèm flash success.
4. **Chấp nhận lời mời:**
   - `InvitationController.accept(invitationId)` → `InvitationService.acceptInvitation` (`@Transactional`) tải invitation, kiểm tra `invitedEmail == currentUser.email`, `status == PENDING`, `expiresAt > now` → đổi `status = ACCEPTED`, tạo mới hoặc tái kích hoạt `HouseholdMember(ACTIVE)` → tạo `Notification` báo cho Owner → đặt `activeHouseholdId` trong session → redirect `/dashboard`.
5. **Thêm Pet:**
   - `PetController.create(@Valid PetForm, MultipartFile avatar)` → `BindingResult` + kiểm tra file ảnh → `PetService.createPet` (`@Transactional`) gọi `guard.requireOwner(userId, activeHouseholdId)` → lưu ảnh qua `LocalFileStorageService` (UUID filename) → lưu `Pet(ACTIVE)` vào `PetRepository` → redirect `/pets/{newId}` kèm flash success.
6. **Tạo Health Record:**
   - `HealthController.createRecord(petId, @Valid HealthRecordForm)` → `BindingResult` → `HealthRecordService.create` (`@Transactional`) tải `Pet`, gọi `guard.requireMember(userId, pet.householdId)` và kiểm tra `pet.status == ACTIVE` → lưu `HealthRecord` (kèm `sourceType`, `sourceName`, `recordedAt = now`, `createdBy`) → nếu có `followUpDate`, sẵn sàng cho Scheduler quét → redirect `/pets/{petId}/health`.
7. **Tạo CareTask:**
   - `CareTaskController.create(@Valid CareTaskForm)` → `BindingResult` (bao gồm kiểm tra `endDate >= startDate` và `daysOfWeek` nếu `WEEKLY`) → `CareTaskService.create` (`@Transactional`) tải `Pet`, gọi `guard.requireMember`, kiểm tra `pet.status == ACTIVE` và `assignedTo` (nếu có) là `HouseholdMember(ACTIVE)` của cùng Household → lưu `CareTask(ACTIVE)` → redirect `/care/schedules`.
8. **Hoàn thành CareTask & Tạo CareLog:**
   - `CareLogController.record(taskId, @Valid CareLogActionForm)` → `BindingResult` → `CareLogService.record` (`@Transactional`) tải `CareTask`, gọi `guard.requireMember`, kiểm tra `careTask.status == ACTIVE` và chưa có `CareLog` cho `(taskId, occurrenceDate)` → lưu `CareLog` (sao chép `task_title_snapshot`, `task_type_snapshot`, `performedBy`, `performedAt`) → nếu `recurrenceType == ONCE` cập nhật `CareTask.status = COMPLETED` → gọi `ReminderSyncService.skipForOccurrence(taskId, occurrenceDate)` → bắt `DataIntegrityViolationException` nếu race condition và báo ai đã hoàn thành → redirect trang trước kèm flash message.
9. **Sinh Reminder (Scheduler):**
   - `ReminderScheduler` (chạy định kỳ) → `ReminderGenerationService.generateDueReminders()` (`@Transactional` theo từng batch/item) truy vấn `CareTaskRepository`, `VaccinationRepository`, `HealthRecordRepository` các mốc sắp đến hạn (Pet `ACTIVE`, chưa có `CareLog`) → tính `dedup_key` → nếu chưa tồn tại trong `ReminderRepository`, chèn bản ghi `Reminder(PENDING/SENT)`.
10. **Tạo Notification:**
    - Từ `ReminderGenerationService` hoặc sự kiện nghiệp vụ (`InvitationService`, `HouseholdMemberService`) → `NotificationService.createIfAbsent(userId, householdId, reminderId, type, title, message, targetUrl, dedupKey)` → kiểm tra/lưu `Notification(UNREAD)` qua `NotificationRepository` (chống trùng bằng `uk_notifications_dedup_key`).
11. **Tạo Expense:**
    - `ExpenseController.create(@Valid ExpenseForm)` → `BindingResult` (`amount > 0`, `expenseDate != null`) → `ExpenseService.create` (`@Transactional`) gọi `guard.requireMember(userId, activeHouseholdId)` → nếu có `petId`, kiểm tra `pet.householdId == activeHouseholdId` và `pet.status == ACTIVE` → lưu `Expense` (`recordedBy = currentUserId`) → redirect `/expenses`.
12. **Dashboard tổng hợp:**
    - `DashboardController.index()` → `ActiveHouseholdResolver.resolve(userId, session)` (nếu không có Household → redirect `/onboarding`) → `DashboardService.getDashboard(userId, activeHouseholdId)` (`@Transactional(readOnly = true)`) gọi `guard.requireMember` → truy vấn song song/tối ưu các Repository: đếm Pet `ACTIVE`, tính danh sách việc hôm nay (`CareTask` + `RecurrenceCalculator` + `CareLog` hôm nay), lịch sắp tới 7 ngày, 8 `CareLog` gần nhất, tổng `Expense` tháng hiện tại, danh sách tiêm phòng/tái khám sắp tới 14 ngày & dị ứng nổi bật → trả view `dashboard/index`.

---

## 6. Spring Scheduling Design (Idempotent & Multi-instance Safe)

### 6.1. Các tác vụ định kỳ
| Job | Chu kỳ (`Asia/Ho_Chi_Minh`) | Mục đích |
| :--- | :--- | :--- |
| `processCareTaskReminders` | Mỗi 5 phút (`0 */5 * * * *`) | Quét `CareTask` đến cửa sổ nhắc `[scheduledTime - remindBeforeMinutes, scheduledTime]`, chưa có `CareLog`, tạo `Reminder` + `Notification`. |
| `processHealthAndVaccinationReminders` | Mỗi ngày lúc 07:30 (`0 30 7 * * *`) | Quét `Vaccination` (còn 7 ngày & đúng ngày) và `HealthRecord.followUpDate` (còn 3 ngày & đúng ngày), tạo `Reminder` + `Notification`. |
| `expirePendingInvitations` | Mỗi giờ (`0 0 * * * *`) | Chuyển các `HouseholdInvitation` ở trạng thái `PENDING` có `expires_at < NOW()` sang `EXPIRED`. |

### 6.2. Thiết kế Idempotent, Timezone & Chống chạy trùng đa Instance
1. **Không phụ thuộc chạy đúng từng giây:** Luôn quét theo **khoảng thời gian (time window)** thay vì so sánh bằng chính xác phút/giây. Nếu server khởi động lại trễ 10 phút, lần quét kế tiếp vẫn bắt được các mốc còn trong cửa sổ hợp lệ.
2. **Chống trùng 2 lớp:**
   - **Lớp 1 (Multi-instance Lock):** Sử dụng **ShedLock (`shedlock-spring` + `shedlock-provider-jdbc-template`)** với bảng `shedlock` trong MySQL (`@SchedulerLock(name = "...", lockAtMostFor = "4m", lockAtLeastFor = "1m")`). Đảm bảo tại một thời điểm chỉ có duy nhất 1 instance ứng dụng chạy job.
   - **Lớp 2 (Database Idempotency):** Khóa `UNIQUE (dedup_key)` trên cả `reminders` và `notifications` đảm bảo dù job chạy lại bao nhiêu lần vẫn không bao giờ tạo thông báo trùng.
3. **Đồng bộ khi lịch thay đổi/hủy:** `ReminderSyncService` được gọi ngay trong transaction khi sửa giờ/hủy `CareTask`, sửa/xóa `Vaccination`/`HealthRecord` hoặc `Archive` Pet để chuyển các `Reminder` chưa gửi thành `CANCELLED` và ẩn (`DISMISSED`) các thông báo nhắc việc chưa đọc không còn hợp lệ.
4. **Timezone thống nhất:** Cố định `ZoneId.of("Asia/Ho_Chi_Minh")` trong `SchedulingConfig`, `DateTimeUtils`, cấu hình JDBC (`serverTimezone=Asia/Ho_Chi_Minh`) và Hibernate (`hibernate.jdbc.time_zone=Asia/Ho_Chi_Minh`).

---

## 7. Error Handling Design

`GlobalExceptionHandler` (`@ControllerAdvice`) xử lý nhất quán toàn bộ ngoại lệ:

| Ngoại lệ | Hành vi xử lý | Trải nghiệm người dùng |
| :--- | :--- | :--- |
| `AccessDeniedHouseholdException` / `AccessDeniedException` | Ghi log cảnh báo (userId, URI, resourceId), trả HTTP `403`. | Hiển thị `error/403.html` rõ ràng kèm nút quay về Dashboard. |
| `ResourceNotFoundException` | Trả HTTP `404`. | Hiển thị `error/404.html` kèm nút quay về Dashboard. |
| `BusinessRuleException` | Không log stacktrace lỗi hệ thống; chuyển hướng kèm flash `errorMessage`. | Banner cảnh báo đỏ dịu giải thích rõ nguyên nhân nghiệp vụ. |
| `DataIntegrityViolationException` | Kiểm tra tên constraint (`uk_care_log_task_occurrence`, `uk_inv_household_pending_email`, `uk_users_email`) → dịch sang thông báo thân thiện. | VD: *"Công việc này đã được thành viên khác ghi nhận trước đó."* |
| `MaxUploadSizeExceededException` | Chuyển hướng kèm flash lỗi dung lượng. | *"Ảnh vượt quá dung lượng tối đa 2MB."* |
| `Exception` (lỗi hệ thống ngoài dự kiến) | Log đầy đủ kèm mã lỗi `errorId` ở server, trả HTTP `500`. | Hiển thị `error/500.html` thân thiện, **tuyệt đối không lộ stacktrace hay câu SQL**. |

---

## 8. Environment Configuration (Local vs Production)

- **`application.yml` (commit lên Git, không chứa secret):**
  ```yaml
  spring:
    application:
      name: pawcare
    profiles:
      active: ${SPRING_PROFILES_ACTIVE:local}
    datasource:
      url: ${DB_URL}
      username: ${DB_USERNAME}
      password: ${DB_PASSWORD}
    jpa:
      open-in-view: false
      hibernate:
        ddl-auto: ${JPA_DDL_AUTO:validate}
      properties:
        hibernate:
          jdbc:
            time_zone: Asia/Ho_Chi_Minh
    flyway:
      enabled: true
    servlet:
      multipart:
        max-file-size: 2MB
        max-request-size: 3MB
  server:
    servlet:
      session:
        cookie:
          http-only: true
          same-site: lax
          secure: ${SESSION_COOKIE_SECURE:false}
  ```
- **`application-prod.yml` (commit lên Git, không chứa secret):** Bật `spring.thymeleaf.cache: true`, đặt `SESSION_COOKIE_SECURE: true`, tắt `show-sql`, chỉ log mức `INFO`/`WARN`.
- **`application-local.yml` (nằm trong `.gitignore`, không commit):** Tắt Thymeleaf cache để reload nhanh khi dev, bật log SQL khi cần.
- **`.env.example` (commit lên Git, chỉ chứa placeholder):** Khai báo mẫu `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_PROFILES_ACTIVE`, `JPA_DDL_AUTO`, `SESSION_COOKIE_SECURE`, `UPLOAD_DIR`.
- **Render Production:** Nhập toàn bộ biến thật trong **Render Dashboard → Environment Variables**.
- **`.gitignore`:** Chặn tuyệt đối `.env`, `.env.*`, `!.env.example`, `local.env`, `*.env`, `application-local.*`, `*.log`, `uploads/`, `target/`.

---

## 9. Các trường hợp kiểm thử bảo mật bắt buộc (Security Test Cases)

| Mã | Kịch bản kiểm thử | Kết quả mong đợi |
| :--- | :--- | :--- |
| **SEC-01** | **IDOR xem/sửa Pet khác Household:** User A (HH 1) gửi `GET /pets/{petOfHH2}` hoặc `POST /pets/{petOfHH2}/edit`. | Trả về `403 Forbidden`, dữ liệu Pet HH 2 không thay đổi. |
| **SEC-02** | **IDOR trên Health, CareTask, CareLog, Expense:** User A đổi ID tài nguyên thuộc HH 2 trong URL/form POST. | Trả về `403 Forbidden`. |
| **SEC-03** | **Thành viên bị xóa dùng lại Session cũ:** User B bị Owner xóa khỏi HH 1, sau đó User B gửi tiếp request truy cập `/dashboard` hoặc `/pets` bằng session cũ. | `ActiveHouseholdResolver` & `HouseholdAccessGuard` từ chối truy cập HH 1 (`403` hoặc điều hướng `/onboarding`), không xem được dữ liệu cũ. |
| **SEC-04** | **Member gọi thao tác chỉ dành cho Owner:** Member gửi `POST /pets/new`, `POST /pets/{id}/archive`, `POST /households/{id}/invitations`, `POST .../members/{m}/remove`, hoặc `POST /expenses/{otherUserExpense}/delete`. | Trả về `403 Forbidden`. |
| **SEC-05** | **Leo thang quyền Admin:** User thường (`ROLE_USER`) truy cập `GET /admin/users` hoặc `POST /admin/users/2/lock`. | Trả về `403 Forbidden`. |
| **SEC-06** | **Admin không vượt quyền Household:** Admin không phải thành viên HH 1 truy cập `/pets/{petOfHH1}`. | Trả về `403 Forbidden`. |
| **SEC-07** | **Thiếu CSRF token:** Gửi request `POST /logout`, `POST /pets/new`, `POST /expenses/new` không có `_csrf` token hợp lệ. | Spring Security chặn với `403 Forbidden`. |
| **SEC-08** | **Tài khoản bị khóa (`LOCKED`):** User bị Admin khóa cố gắng đăng nhập tại `/login`. | Đăng nhập thất bại, chuyển hướng `/login?locked=true`, không tạo phiên xác thực. |
| **SEC-09** | **Chấp nhận lời mời của người khác:** User C cố gọi `POST /invitations/{idOfUserB}/accept`. | Bị từ chối (`403 Forbidden` / `BusinessRuleException`), lời mời giữ nguyên `PENDING`. |
| **SEC-10** | **Upload file độc hại / vượt dung lượng:** Upload file `.exe`/`.html` đổi đuôi hoặc ảnh > 2MB vào ảnh Pet. | Server từ chối, không lưu file lên ổ đĩa và báo lỗi validation. |

---

## 10. Kế hoạch triển khai theo từng Phase (Sẵn sàng cho Prompt 5.0+)

| Phase | Nội dung triển khai | Kiểm tra & Xác nhận đầu ra |
| :--- | :--- | :--- |
| **Phase 5.0** | Khởi tạo Maven Spring Boot (Java 17), `.gitignore`, `.env.example`, `application.yml`, Flyway `V1__init_schema.sql` (+ bảng `shedlock`), `BaseAuditEntity`, `GlobalExceptionHandler`, `SecurityConfig` và bộ CSS Tokens + App Layouts (`@ui-ux-pro-max`). | `mvn test-compile`, kiểm tra Flyway migration & `.gitignore` (`git check-ignore`). |
| **Phase 5.1** | Module `user` & `security`: Đăng ký, đăng nhập/đăng xuất, Profile, Đổi mật khẩu, Admin Users (`LOCK`/`UNLOCK`) + Landing Page. | Unit Test `AuthService` & Security MockMvc (`SEC-05`, `SEC-07`, `SEC-08`) + `@lint-and-validate`. |
| **Phase 5.2** | Module `household` & `invitation`: Tạo Household, `ActiveHouseholdResolver`, `HouseholdAccessGuard`, Mời/Chấp nhận/Từ chối/Hủy, Quản lý thành viên & bảo vệ Owner cuối. | Unit/MockMvc Test (`SEC-03`, `SEC-04`, `SEC-09`, Last Owner) + `@lint-and-validate`. |
| **Phase 5.3** | Module `pet` & `health`: CRUD & Archive/Restore Pet, Upload ảnh an toàn, HealthRecord, Vaccination, Health Timeline + Medical Disclaimer. | Unit/MockMvc Test (`SEC-01`, `SEC-06`, `SEC-10`, Archive cascade) + `@lint-and-validate`. |
| **Phase 5.4** | Module `care`, `reminder` & `notification`: CareTask lặp lại, `RecurrenceCalculator`, CareLog bất biến chống trùng, `ReminderScheduler` + ShedLock, `ReminderSyncService`, Notification Center. | Unit Test `RecurrenceCalculator`, double-complete `CareLog`, idempotent `Reminder` + `@lint-and-validate`. |
| **Phase 5.5** | Module `expense` & `dashboard`: CRUD Expense (soft delete), thống kê theo tháng, Dashboard tổng hợp Active Household. | Unit Test `ExpenseService` (`SEC-02`, `SEC-04`) & `DashboardService` + `@lint-and-validate`. |
| **Phase 5.6** | Kiểm thử tích hợp toàn diện, rà soát Responsive (`375px`/`768px`/`1024px`/`1440px`), bảo mật, hoàn thiện `README.md` và cấu hình deploy Render. | Toàn bộ `mvn test` xanh, rà soát secret/Git trước khi bàn giao. |
