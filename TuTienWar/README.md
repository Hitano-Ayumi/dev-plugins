# ⚔️ TuTienWar

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.x%20(Paper%20%2F%20UniverseSpigot)-48FB6A?style=flat-square)
![Java](https://img.shields.io/badge/Java-21%2B-orange?style=flat-square)
![Version](https://img.shields.io/badge/Version-1.0.0-blue?style=flat-square)
![Depend](https://img.shields.io/badge/Depend-TuTienCore-purple?style=flat-square)

**TuTienWar** là addon **Tông Môn Chiến** chuyên biệt cho máy chủ **SMP Tu Tiên (3FMC)**, tích hợp trực tiếp vào hệ thống `/tongmon` có sẵn của `TuTienCore`. Plugin mang đến 4 chế độ giao tranh & tu luyện quy mô Tông Môn, hệ thống Buff & Hào quang Bá Chủ 3D, bảo vệ PvP toàn diện và hỗ trợ đầy đủ `PlaceholderAPI` / `TimeEvents`.

---

## ✨ Tính năng nổi bật

### 🏆 4 Chế độ Sự kiện & Giao tranh
1. **Chiếm Linh Mạch / Cứ Điểm (`Capture / KOTH`)**
   - Tranh đoạt khu vực WorldGuard (`Capture.Region`), tích điểm theo mỗi giây giữ trụ (`PointsPerHoldSecond`) và điểm hạ gục trong/ngoài vùng.
   - Hỗ trợ **chiếm trọn tức thì** khi 1 Tông Môn giữ trụ liên tục đủ thời gian (`InstantCaptureSeconds`, mặc định `180s`).
   - Tự động phát thưởng Top 1–3, MVP và cộng trực tiếp `GuildPower` vào `TuTienCore`.

2. **Thách Đấu Tông Môn 1v1 (`Duel / Chiến Thư`)**
   - Gửi và chấp nhận Chiến Thư giữa 2 Tông Môn (`/tmwar challenge` & `/tmwar accept`).
   - Hỗ trợ **đặt cược Tiền (`Vault`) và Linh Thạch (`ProtocolScore2`)** có giới hạn trần (`MaxWagerMoney`, `MaxWagerLinhThach`).
   - Kiểm soát số thành viên online tối thiểu mỗi phe (`MinOnlinePerSide`), cooldown tái đấu và cộng/trừ `GuildPower` sau trận.

3. **Loạn Chiến Tông Môn (`FFA`)**
   - Giao tranh tự do toàn đấu trường hoặc giới hạn trong một WorldGuard region (`FFA.ArenaRegion`).
   - Hỗ trợ vùng nóng **Hotzone ×2 điểm** (`FFA.BonusRegion`) kèm tùy chọn **chặn farm điểm bằng Cung/Nỏ trong Hotzone** (`NoBowPointsInHotzone`).

4. **Linh Mạch Giáng Thế (`LinhMach`)**
   - Kết hợp **tọa thiền tăng tốc Linh Khí** và **PvP bảo kê tranh đoạt**: chia thành nhiều đợt (`TotalWaves`), tự động báo trước và dịch chuyển ngẫu nhiên trong danh sách điểm (`Spots`).
   - **3 Phẩm chất Linh Mạch:** *Linh Mạch Thường* (`1.0x`), *Linh Mạch Tinh Khiết* (`1.15x`), *Thiên Địa Linh Mạch* (`1.40x`) với trọng số theo từng đợt.
   - **Hiệu ứng 3D tầm xa (không phá block map):** Cột sáng kiểu Beacon (`BlockDisplay`, nhìn thấy từ 250+ block), biển tên nổi (`TextDisplay`), vòng trận pháp & xoắn ốc particle tự hóa đỏ khi có **Tranh Chấp**.
   - **Cơ chế chiến thuật sâu:**
     - Giữ `Shift` trong vòng để tự động ngồi tọa thiền (`GSit`).
     - **Tranh Chấp (`ContestedMultiplier`)** khi có từ 2 thế lực trở lên trong vòng.
     - **Chia Loãng (`Dilution`)** khi quá nhiều người ngồi cùng lúc để khuyến khích chia người ra vòng ngoài bảo kê.
     - **Đánh bật tọa thiền cận chiến** kèm thời gian khóa ngồi lại (`MeleeUnseatCooldownSeconds`).
     - **Thưởng Bảo Kê (`DefenderKillBonus`)** cho người hạ đối thủ quanh vòng, **scale thưởng theo 15 bậc Rank** (`tutien.linhkhi.<rank>`) và **chống treo clone theo IP** (`MaxAccountsPerIp`).

### 👑 Buff Bá Chủ & Hào Quang 3D (`OverlordBuff`)
- Tông Môn vô địch Chiếm Linh Mạch / Loạn Chiến nhận danh hiệu & **Buff Bá Chủ** trong thời hạn cấu hình (mặc định 2 giờ):
  - Tăng Máu tối đa (`BonusMaxHealth`), Sát thương (`BonusAttackDamage`) và nhịp hồi Linh Khí định kỳ (`BonusLinhKhiPerPulse`).
  - Viền phát sáng (`Glowing`) tùy chỉnh 12 màu.
  - **6 kiểu Hào Quang Particle 3D:** `BLOOD_LOTUS`, `CRIMSON_SPIRAL`, `BLOOD_CROWN`, `IMPERIAL_GOLD`, `SOVEREIGN_SPARK`, `CELESTIAL_JADE` (hỗ trợ xem trước và đổi trực tiếp trong game bằng `/tmwaradmin aura`).

### 🛡️ Bảo vệ PvP & Chống lạm dụng
- **Chống đánh nhầm đồng môn** (`BlockFriendlyFireAlways`) theo dữ liệu Tông Môn `TuTienCore`.
- **Giữ đồ & EXP khi tử trận** (`KeepInventoryInWar`) — an toàn tuyệt đối cho trang bị `MMOItems` / Donate.
- **Anti-Farm Kill Cooldown** chống cày điểm hạ gục lặp lại trên cùng 1 mục tiêu.
- **Chặn bắn cung / nỏ / thuốc ném / Ender Pearl** xuyên vùng an toàn (`NoProjectileRegions`, `BlockPearlAcrossSafeZone`).
- **Khóa bay cứng (`/fly`)** trong đấu trường và khi tham chiến (`NoFlyRegions`, `NoFlyInActiveWar`).
- **Chặn `/pvp` & `/pvptoggle`** trong map War, hỗ trợ cooldown riêng cho vật phẩm PvP (`ENDER_PEARL`, `WIND_CHARGE`, `CHORUS_FRUIT`, `ENCHANTED_GOLDEN_APPLE`).
- **Chuỗi hạ gục (`KillStreak`):** *Tam Liên Trảm* (3), *Sát Thần Giáng Thế* (5), *Vô Địch Thiên Hạ* (8) kèm điểm thưởng.
- **Chế độ Tester-Only (`Testing.TesterOnlyMode`):** Cho phép Mod/Tester kiểm thử âm thầm ngay trên server chính mà người chơi thường không nhìn thấy sự kiện.

### 🖥️ Giao diện & Lưu trữ
- Menu GUI `/tmwar` có viền động (`AnimatedBorder`), xem nhanh sự kiện, gửi Chiến Thư, **Thiên Bảng Chiến Lực**, **BXH Sát Thủ** và lịch sử chiến tích.
- Lưu trữ bền vững qua `ProtocolBaseData` kèm file JSON dự phòng.

---

## 📦 Yêu cầu & Phụ thuộc

- **Server:** Paper / Purpur / UniverseSpigot `1.21+`
- **Java:** JDK `21+`
- **Bắt buộc (`depend`):**
  - `TuTienCore`
- **Tùy chọn (`softdepend` — tự động kích hoạt khi có mặt):**
  - `WorldGuard` — quản lý vùng Chiếm Linh Mạch, FFA, Hotzone, SafeZone, NoFly
  - `ProtocolBaseData` — lưu trữ dữ liệu chiến tích & BXH
  - `ProtocolScore2` — thưởng & cược **Linh Thạch**
  - `Vault` / `XConomy` — thưởng & cược **Tiền**
  - `PlaceholderAPI` — hiển thị placeholder lên Scoreboard / Hologram (`GHolo`)
  - `GSit` — tự động ngồi tọa thiền trong Linh Mạch
  - `PvPToggle` — ép bật PvP & khóa tắt PvP khi vào sự kiện
  - `MythicLib` — tích hợp chỉ số & sát thương RPG
  - `SmallEssentials2` — tương thích tiện ích máy chủ

---

## 🚀 Cài đặt & Triển khai nhanh

1. Sao chép file `TuTienWar-1.0.0.jar` vào thư mục `plugins/` của server.
2. Khởi động server để plugin tự tạo `plugins/TuTienWar/config.yml` và `lang.yml`.
3. Thiết lập nhanh các vùng đấu trường ngay trong game:
   ```text
   /tmwaradmin setzone [tên_region]                # Đặt vùng Chiếm Linh Mạch (KOTH)
   /tmwaradmin setffa <tên_region|world>           # Đặt đấu trường Loạn Chiến (FFA)
   /tmwaradmin sethotzone <tên_region|off>         # Đặt vùng Hotzone x2 điểm FFA
   /tmwaradmin linhmach addspot <id> [r] [tên...]  # Thêm tọa độ xuất hiện Linh Mạch
   ```
4. **Mở cho toàn bộ người chơi sau khi test xong:**
   Mặc định `Testing.TesterOnlyMode` trong `config.yml` đang đặt là `true` (chỉ người có quyền `tutienwar.tester` hoặc OP mới thấy/tham gia). Đổi thành `false` rồi chạy:
   ```text
   /tmwaradmin reload
   ```
5. **Tích hợp lịch tự động (`TimeEvents`):**
   - Chiếm Linh Mạch (VD: 07:00, 14:00, 21:00): `tmwaradmin start capture`
   - Loạn Chiến Tông Môn: `tmwaradmin start ffa`
   - Linh Mạch Giáng Thế (VD: 12:00, 18:00, 22:00): `tmwaradmin linhmach autostart` *(tự kiểm tra `MinOnlineToStart`)*

---

## 📜 Danh sách Lệnh

### Lệnh Người chơi (`/tmwar`)
*Aliases: `/war`, `/tongmonwar`, `/chiemtongmon`*

| Lệnh | Mô tả |
|---|---|
| `/tmwar` hoặc `/tmwar menu` | Mở giao diện Trung Tâm Tông Môn Chiến |
| `/tmwar challenge <TôngMôn> [Tiền] [LinhThạch]` | Gửi Chiến Thư thách đấu 1v1 (có thể đặt cược) |
| `/tmwar accept <TôngMôn>` | Chấp nhận Chiến Thư 1v1 từ Tông Môn khác |
| `/tmwar top` | Mở Thiên Bảng Chiến Lực Tông Môn |
| `/tmwar history` (hoặc `mvp`) | Xem BXH Sát Thủ & lịch sử các trận War |
| `/tmwar help` | Xem hướng dẫn lệnh nhanh |

### Lệnh Quản trị (`/tmwaradmin`)
*Aliases: `/waradmin`, `/chiemtongmonadmin` — Yêu cầu quyền `tutienwar.admin`*

| Lệnh | Mô tả |
|---|---|
| `/tmwaradmin start <capture\|ffa\|linhmach> [giây]` | Bắt đầu sự kiện (tùy chọn thời lượng) |
| `/tmwaradmin stop [award\|cancel]` | Kết thúc sự kiện đang chạy (`award` = phát thưởng, `cancel` = hủy) |
| `/tmwaradmin linhmach start [giây]` | Ép mở sự kiện Linh Mạch Giáng Thế (bỏ qua `MinOnlineToStart`) |
| `/tmwaradmin linhmach autostart [giây]` | Mở tự động cho `TimeEvents` (kiểm tra `MinOnlineToStart`) |
| `/tmwaradmin linhmach stop [award\|cancel]` | Kết thúc Linh Mạch đang diễn ra |
| `/tmwaradmin linhmach nextspot` | Dịch chuyển ngay Linh Mạch sang vị trí/đợt tiếp theo |
| `/tmwaradmin linhmach addspot <id> [bán_kính] [tên...]` | Lưu vị trí đang đứng làm điểm spawn Linh Mạch |
| `/tmwaradmin linhmach removespot <id>` | Xóa điểm spawn Linh Mạch theo ID |
| `/tmwaradmin linhmach listspots` | Xem toàn bộ danh sách điểm Linh Mạch đã lưu |
| `/tmwaradmin linhmach info` | Xem chi tiết phiên Linh Mạch đang hoạt động |
| `/tmwaradmin overlord <TôngMôn\|clear>` | Trao hoặc gỡ Buff Bá Chủ thủ công |
| `/tmwaradmin aura <list\|off\|toggle\|kiểu> [màu] [giây]` | Xem danh sách, bật/tắt hoặc xem thử Hào Quang Bá Chủ |
| `/tmwaradmin aura set <kiểu> [màu]` | Đổi ngay kiểu Hào Quang & màu viền phát sáng và lưu config |
| `/tmwaradmin setzone [region]` | Đặt vùng Chiếm Linh Mạch theo vị trí đang đứng |
| `/tmwaradmin setffa [region\|world]` | Đặt đấu trường Loạn Chiến FFA |
| `/tmwaradmin sethotzone [region\|off]` | Đặt hoặc tắt vùng Hotzone ×2 điểm FFA |
| `/tmwaradmin clearkills <player\|set\|guild\|all>` | Xóa hoặc chỉnh sửa dữ liệu điểm hạ gục |
| `/tmwaradmin resetdata <antifarm\|history\|guildstats\|all>` | Đặt lại dữ liệu thống kê / bộ lọc anti-farm |
| `/tmwaradmin debug` | Kiểm tra khớp World, Region WorldGuard, Tông Môn & Aura tại vị trí đứng |
| `/tmwaradmin info` | Kiểm tra nhanh trạng thái các hook (WG, GSit, MythicLib, PvPToggle, Spots) |
| `/tmwaradmin reload` | Tải lại `config.yml`, `lang.yml` và làm mới Aura/Buff online |

---

## 🔐 Quyền hạn (Permissions)

| Permission | Mặc định | Mô tả |
|---|:---:|---|
| `tutienwar.use` | `true` | Tham gia sự kiện và mở GUI `/tmwar` |
| `tutienwar.tester` | `op` | Được phép test khi bật `Testing.TesterOnlyMode: true` |
| `tutienwar.admin` | `op` | Toàn quyền sử dụng `/tmwaradmin` |
| `tutienwar.bypass.safezone` | `op` | Bỏ qua chặn bắn cung/ném vật phẩm ở `NoProjectileRegions` |
| `tutienwar.bypass.fly` | `op` | Bỏ qua khóa bay cứng ở `NoFlyRegions` |
| `tutienwar.bypass.itemcooldown` | `op` | Bỏ qua thời gian hồi chiêu vật phẩm PvP ở map War |

---

## 🏷️ PlaceholderAPI (`%tmwar_*%`)

### Trạng thái & Sự kiện đang chạy (dùng cho Scoreboard / GHolo)
| Placeholder | Kết quả |
|---|---|
| `%tmwar_status%` | `Đang diễn ra` / `Chưa bắt đầu` |
| `%tmwar_active_mode%` | Chế độ đang chạy (`Chiếm Linh Mạch`, `Loạn Chiến Tông Môn`, `Linh Mạch Giáng Thế`, `Không có`) |
| `%tmwar_time_left%` | Thời gian còn lại của sự kiện hiện tại |
| `%tmwar_event_holder%` | Tông Môn đang giữ trụ / `Đang tranh chấp` / `Trống` |
| `%tmwar_event_hold_time%` | Thời gian giữ trụ liên tục (VD: `45/180s`) |
| `%tmwar_event_mvp_name%` / `%tmwar_event_mvp_kills%` | Tên & số hạ gục của MVP trận hiện tại |
| `%tmwar_event_top_guild_<1-10>%` | Tên Tông Môn Top N trong trận đang chạy |
| `%tmwar_event_top_score_<1-10>%` | Điểm số Top N trong trận đang chạy |
| `%tmwar_event_top_line_<1-10>%` | Dòng ghép `TênTôngMôn (Điểmđ)` |

### Linh Mạch Giáng Thế
| Placeholder | Kết quả |
|---|---|
| `%tmwar_linhmach_active%` | `true` / `false` |
| `%tmwar_linhmach_spot%` / `%tmwar_linhmach_coords%` | Tên địa điểm & tọa độ Linh Mạch hiện tại |
| `%tmwar_linhmach_quality%` | Phẩm chất Linh Mạch hiện tại |
| `%tmwar_linhmach_wave%` | Đợt hiện tại (VD: `2/3`) |
| `%tmwar_linhmach_time%` / `%tmwar_linhmach_shift_time%` | Thời gian còn lại tổng & thời gian tới lần dịch chuyển kế tiếp |
| `%tmwar_linhmach_contested%` | `Đang tranh chấp` / `Ổn định` |
| `%tmwar_linhmach_sitters%` / `%tmwar_linhmach_efficiency%` | Số người đang ngồi tọa thiền & hiệu suất hiện tại (`%`) |

### Bá Chủ, Bảng Xếp Hạng & Thống kê Cá nhân / Tông Môn
| Placeholder | Kết quả |
|---|---|
| `%tmwar_overlord_sect%` / `%tmwar_overlord_time%` | Tên Tông Môn Bá Chủ & thời gian Buff còn lại |
| `%tmwar_top_guild_name_<1-10>%` / `%tmwar_top_guild_power_<1-10>%` | Top 10 Tông Môn theo chiến lực `TuTienCore` |
| `%tmwar_top_killer_name_<1-10>%` / `%tmwar_top_killer_kills_<1-10>%` | Top 10 Sát Thủ toàn thời gian |
| `%tmwar_player_kills%` | Tổng số hạ gục của người chơi |
| `%tmwar_guild_power%` / `%tmwar_guild_wins%` / `%tmwar_guild_losses%` | Chiến lực, số trận thắng & thua của Tông Môn người chơi |
| `%tmwar_guild_event_score%` / `%tmwar_guild_event_rank%` | Điểm & thứ hạng hiện tại của Tông Môn trong sự kiện đang chạy |

---

## 🛠️ Cấu trúc mã nguồn & Build

```text
TuTienWar/
├── plugin-deps.txt                      # Danh sách JAR phụ thuộc cục bộ dùng khi compile
└── src/main/
    ├── java/me/sfclog/tutienwar/
    │   ├── Main.java                    # Khởi tạo plugin, manager, listener & command
    │   ├── command/                     # WarCommand (/tmwar), WarAdminCommand (/tmwaradmin)
    │   ├── gui/                         # WarGui, WarMenuManager (GUI động)
    │   ├── hook/                        # TuTienBridge, EconomyHooks, WorldGuardHook, LinhMachHooks, PlaceholderHook
    │   ├── listener/                    # WarListener, LinhMachListener
    │   ├── manager/                     # WarEventManager, LinhMachManager, OverlordBuffManager, LangManager
    │   ├── model/                       # WarData
    │   ├── storage/                     # WarStorage (ProtocolBaseData + JSON)
    │   └── util/                        # ItemUtil, TextUtil
    └── resources/
        ├── plugin.yml
        ├── config.yml
        └── lang.yml
```

### Biên dịch từ mã nguồn
Yêu cầu JDK 21+ (khuyên dùng JDK 25 theo môi trường SMP) và các JAR thư viện trong `plugins/` liệt kê tại `plugin-deps.txt`:

```powershell
powershell -ExecutionPolicy Bypass -File "e:\SMP\.agents\skills\smp-plugin-dev\scripts\build-plugin.ps1" -PluginDir "e:\SMP\dev-plugins\TuTienWar"
```

File đầu ra sau khi build nằm tại `dist/TuTienWar-1.0.0.jar`.

---

## 📄 Giấy phép

Dự án nội bộ phát triển cho hệ sinh thái **SMP Tu Tiên — Trường Sinh Pháp (3FMC)**.
