# Vanilla Map Enhance

**Tiếng Việt** · [English](README.en.md)

Mod Fabric cho Minecraft `26.3`, giúp bản đồ gốc dễ đọc và có chiều sâu hơn mà vẫn giữ nguyên định dạng dữ liệu vanilla. Mod cải thiện bảng màu theo quần xã, bổ sung đổ bóng 2 chiều khi tô bản đồ và cung cấp cuốn sổ bản đồ chi tiết tối đa kèm chế độ xem địa hình nổi 2.5D. Người chơi và chủ server có thể tự chỉnh toàn bộ bảng màu qua tệp JSON.

## Tính năng

### Màu bản đồ tự nhiên hơn
- Bỏ qua cỏ thấp, cỏ cao, cỏ khô, dương xỉ, bụi cây (`bush`), bụi cây chết và kính màu khi quét bề mặt, giúp bản đồ hiện rõ nền đất bên dưới thay vì các chấm xanh rải rác.
- Hoa hiện đúng màu thực tế, dung nham mang sắc cam ở mức sáng cao nhất, đường ray hiện màu kim loại và đèn redstone đổi màu theo trạng thái bật/tắt.
- Cỏ, lá cây và nước tự đổi sắc độ theo quần xã: cỏ Savanna và Badlands ngả xanh ô-liu; đầm lầy có màu rêu và nước sẫm; biển ấm mang sắc xanh ngọc; vùng Taiga, Meadow và khu vực lạnh có tông xanh trầm; lá vân sam, bạch dương, rừng rậm tối màu hơn còn lá rừng nhiệt đới xanh tươi để phân biệt rõ từng khu rừng.
- Kính màu làm tối các khối nằm bên dưới nó. Đèn đồng khi bật sáng ngả vàng và giảm dần độ sáng theo mức oxy hóa.

Danh sách quy tắc mặc định nằm trong [`default.json`](src/main/resources/vanilla_map_enhance/map_colors/default.json). Bạn có thể tự điều chỉnh lại theo hướng dẫn ở mục [Tùy chỉnh màu](#tùy-chỉnh-màu).

### Đổ bóng địa hình 2 chiều
- Ánh sáng chiếu từ hướng Tây Bắc, tính chênh lệch độ cao trên cả hai trục Bắc–Nam và Đông–Tây (bản gốc vanilla chỉ xét trục Bắc–Nam).
- Tận dụng đủ 4 mức sáng của bản đồ vanilla: sườn dốc 1 khối tách bạch rõ ràng, hạn chế nhiễu bàn cờ, còn vách đá cao từ 3 khối trở lên dùng mức tối nhất.
- Mặt nước chia thành 4 mức độ sâu từ vùng nước nông tới vực sâu đại dương.
- Chỉ đọc các chunk đã nạp sẵn, không ép tải thêm chunk mới.

### Xem bản đồ khi chèo thuyền
- Bản đồ rời (`filled_map`) và sổ bản đồ vẫn hiển thị trên cả tay chính lẫn tay phụ trong lúc đang chèo thuyền.

### Sổ bản đồ và chế độ địa hình nổi 2.5D
- **Chế độ tạo và sử dụng:** ghép 1 Sách + 1 Bản đồ trống (không cần bàn chế tạo). Khi mang theo trong túi đồ, sổ tự tạo và cập nhật các mảnh bản đồ `128 × 128` ở mức chi tiết tối đa (`scale = 0`), tự mở sẵn các mảnh lân cận trong tầm quét để không bị khuyết góc.
- **Thao tác nhanh:** nhấp chuột phải bằng tờ `filled_map` chưa khóa (chi tiết tối đa) lên sổ trong túi đồ để gộp vào tập bản đồ; nhấp chuột phải vào cờ (banner) để ghim hoặc gỡ mốc; nhấp chuột phải ra không trung để mở màn hình bản đồ thế giới (kéo để di chuyển, cuộn để thu phóng, xem la bàn, tọa độ con trỏ và nút quay về vị trí người chơi); khi cầm sổ trên tay, mảnh bản đồ gần nhất sẽ hiện trực tiếp như một tờ bản đồ thường.
- **Chế độ nổi 2.5D và đường đồng mức:** chuyển bật/tắt 2.5D trực tiếp ngay trên màn hình bản đồ. Khi tô bản đồ ở chế độ `scale = 0`, server ghi lại cao độ bề mặt vào một tệp riêng (`map_heights/*`) nằm ngoài dữ liệu NBT vanilla và chỉ đồng bộ những mảnh đang hiển thị trên màn hình (có cơ chế đọc tạm từ chunk client nếu chơi trên server không cài mod). Chế độ 2.5D tự tắt ở các chiều không gian có trần kín như Nether, còn đường đồng mức hoạt động được cả ở 2D lẫn 2.5D.
- **Màn hình Cài đặt:** mở từ nút **Cài đặt** trên màn hình bản đồ để chọn **Loại render** (`Vanilla Enhance` hoặc `Pure Vanilla`, lưu ở phía server và cần quyền điều hành khi chơi mạng), bật/tắt **Đường đồng mức** cùng độ đậm, bật/tắt **Hiện tọa độ**, và tinh chỉnh các thông số 2.5D phía client như độ sâu parallax, kiểu địa hình (**Mượt** hoặc **Khối vuông**), độ mịn dò tia (`Nhanh`, `Cân bằng`, `Cao`), độ đậm bóng vách & hốc, góc nhìn theo chuột hay cố định, đảo chiều nghiêng và mặt phẳng neo (mực nước biển hoặc độ cao người chơi).

## Tùy chỉnh màu và cấu hình

Lần đầu mở thế giới, mod tạo các tệp sau trong thư mục `config/vanilla_map_enhance/`:

| Tệp | Vai trò |
|---|---|
| `colors.json` | Tệp cấu hình màu của bạn. Các quy tắc ở đây được ưu tiên xét trước bảng màu mặc định. |
| `colors.default.json` | Bản sao tham khảo của bảng màu mặc định. Tệp này bị ghi đè mỗi lần nạp lại nên không sửa trực tiếp tại đây. |
| `settings.json` | Lưu loại render mặc định của server (`enhanced` hoặc `vanilla`). |
| `client_settings.json` | Lưu các thiết lập hiển thị 2.5D trên máy người chơi. |

Sau khi sửa `colors.json`, gõ `/vme reload` trong game (cần quyền điều hành) hoặc chạy `/reload`. Màu sắc trên bản đồ sẽ cập nhật dần khi bạn đi qua khu vực đó lần nữa, hoặc bạn có thể chạy `/vme repaint` để tô lại nền toàn bộ các mảnh bản đồ đã khám phá trong sổ đang mang mà không cần đi bộ lại. Lệnh `/vme reload` cũng báo ngay các lỗi cú pháp, tên khối hoặc tên màu không hợp lệ; danh sách cảnh báo đầy đủ được ghi trong log server.

> Màu bản đồ và loại render được tính ở phía **server**. Khi chơi đơn, máy của bạn đóng vai trò server. Khi chơi mạng, cấu hình nằm trên server mới có hiệu lực.

### Cấu trúc tệp `colors.json`

```json
{
  "replace_defaults": false,
  "slope_shading": true,
  "skip": ["minecraft:leaf_litter[segment_amount=1|2]"],
  "unskip": ["minecraft:bush"],
  "rules": [
    { "blocks": "minecraft:lava", "color": "fire" },
    { "blocks": "minecraft:grass_block", "biomes": "minecraft:plains", "color": "color_light_green" },
    { "blocks": "#minecraft:leaves", "biomes": "temperature<=0.3", "darken": 1 },
    { "blocks": "othermod:glowing_moss", "brightness": "high" }
  ]
}
```

Tệp phải tuân thủ chuẩn JSON nghiêm ngặt (không chứa chú thích, không có dấu phẩy thừa ở phần tử cuối). Nếu sai cú pháp, mod sẽ báo dòng/cột bị lỗi và tạm dùng bảng màu mặc định.

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `replace_defaults` | `false` | Đặt `true` để bỏ qua bảng màu mặc định và chỉ áp dụng quy tắc riêng của bạn. |
| `slope_shading` | `true` | Đặt `false` để tắt đổ bóng 2 chiều và quay về cách tô bóng gốc của vanilla. |
| `skip` | `[]` | Danh sách khối được nhìn xuyên qua khi quét bề mặt, cộng thêm vào danh sách mặc định. |
| `unskip` | `[]` | Loại bỏ khối khỏi danh sách `skip` (kể cả danh sách mặc định). |
| `rules` | `[]` | Danh sách quy tắc tô màu, chi tiết ở bảng dưới. |

### Cấu trúc một quy tắc

| Khóa | Bắt buộc | Ý nghĩa |
|---|---|---|
| `blocks` | có | Chuỗi hoặc danh sách chuỗi như `"minecraft:lava"`, thẻ khối `"#minecraft:leaves"`, khối kèm trạng thái `"minecraft:redstone_lamp[lit=true]"`, hỗ trợ nhiều giá trị bằng `\|` (`"[segment_amount=1\|2]"`). Dùng được cho cả khối từ mod khác. |
| `biomes` | không | Quần xã `"minecraft:swamp"`, thẻ quần xã `"#minecraft:is_taiga"`, hoặc điều kiện nhiệt độ `"temperature<=0.3"` (hỗ trợ `<`, `<=`, `>`, `>=`). Bỏ trống nếu áp dụng cho mọi quần xã. |
| `color` | * | Tên màu bản đồ hợp lệ (xem danh sách bên dưới). |
| `darken` | * | Số bậc làm tối thêm từ `0` đến `3`, áp dụng sau bước đổ bóng địa hình hoặc độ sâu nước. |
| `brightness` | * | Ép một mức sáng cố định (`high`, `normal`, `low`, `lowest`) cho cả cột khối, ví dụ kính màu làm tối vật thể bên dưới. Không dùng chung với `biomes`. |

\* Mỗi quy tắc phải có ít nhất một trong ba khóa `color`, `darken`, `brightness`.

**Thứ tự ưu tiên:** quy tắc được duyệt từ trên xuống dưới. Với từng thuộc tính (`color`, `darken`, `brightness`), quy tắc đầu tiên khớp điều kiện và có khai báo thuộc tính đó sẽ được chọn, vì vậy hãy đặt quy tắc chi tiết (có `biomes`) lên trên quy tắc chung. Toàn bộ quy tắc trong `colors.json` luôn chạy trước bảng màu mặc định.

Một khối mà vanilla vốn bỏ qua không vẽ (như đường ray) sẽ tự hiện lên bản đồ nếu có quy tắc `color` không kèm `biomes` dành cho nó.

### Tên màu hợp lệ

`grass` `sand` `wool` `fire` `ice` `metal` `plant` `snow` `clay` `dirt` `stone` `water` `wood` `quartz` `color_orange` `color_magenta` `color_light_blue` `color_yellow` `color_light_green` `color_pink` `color_gray` `color_light_gray` `color_cyan` `color_purple` `color_blue` `color_brown` `color_green` `color_red` `color_black` `gold` `diamond` `lapis` `emerald` `podzol` `nether` `terracotta_white` `terracotta_orange` `terracotta_magenta` `terracotta_light_blue` `terracotta_yellow` `terracotta_light_green` `terracotta_pink` `terracotta_gray` `terracotta_light_gray` `terracotta_cyan` `terracotta_purple` `terracotta_blue` `terracotta_brown` `terracotta_green` `terracotta_red` `terracotta_black` `crimson_nylium` `crimson_stem` `crimson_hyphae` `warped_nylium` `warped_stem` `warped_hyphae` `warped_wart_block` `deepslate` `raw_iron` `glow_lichen`

Bảng xem trước các màu này nằm ở [docs/vanilla-map-colors.html](docs/vanilla-map-colors.html).

## Build từ mã nguồn

Yêu cầu JDK 25.

```bash
./gradlew build                          # build/libs/vanilla_map_enhance-<version>.jar
./gradlew build -PenableDebugTools=true  # kèm công cụ debug, tệp jar có hậu tố -debug
```

Quá trình build tự chạy kèm bộ unit test, bao gồm bước đối chiếu toàn bộ `default.json` với registry khối của vanilla để phát hiện sớm lỗi gõ sai tên khối, thuộc tính hay tên màu.

### Công cụ debug (chỉ có khi build với `-PenableDebugTools=true`)
- Thêm 2 cuốn sổ trong tab Operator Utilities và Tools & Utilities: **Vanilla** (màu gốc) và **Master** (màu của mod kèm công cụ quét/dịch chuyển). Có thể mang chung với sổ chính để so sánh trực tiếp cùng một khu vực.
- Sổ Master: `Ctrl + chuột trái` để dịch chuyển tới vị trí con trỏ, `Ctrl + chuột phải` (giữ và kéo) để quét nạp từng ô bản đồ và tự động đồng bộ cho toàn bộ các cuốn sổ đang mang trong túi đồ theo đúng chế độ màu của từng cuốn.
- Lệnh `/vme_debug rescan [bán kính]`: quét lại các ô quanh người chơi và đồng bộ cho cả các cuốn sổ khác đang mang.

## Ghi công và giấy phép

- Phát hành theo giấy phép MIT, xem chi tiết tại [LICENSE](LICENSE).
- **Mã kế thừa (MIT):** logic màu bản đồ, cấu trúc lưu trữ sổ bản đồ, hiển thị bản đồ khi chèo thuyền và khung màn hình sổ bản đồ được kế thừa và chỉnh sửa từ [Jab's Fixed Minecraft](https://github.com/GreenJAB/fixed-minecraft) của Green_Jab (Joshua Baikie), cùng các phần ghi công của Nettakrim. Toàn văn giấy phép gốc xem ở [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- **Tham khảo thiết kế (không sao chép mã):** Xaero's World Map (xaero96) được dùng làm mốc đối chiếu cho phần đổ bóng 2 chiều hướng Tây Bắc, nền tối của màn hình bản đồ và cân bằng sắc độ quần xã/đại dương.
